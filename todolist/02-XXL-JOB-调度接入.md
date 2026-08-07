# TASK-02：XXL-JOB 调度接入

> 状态：待执行（规划文档）
> 前置：基础设施 7 件套 healthy；Nacos 快照最新（见 `00-总览` 第五节）
> 关联：TASK-01（ES 增量补偿任务消费 `es_sync_task` 表，本任务实现消费侧；若 TASK-01 未完成，本任务可先做阅读量回写 + 日志归档两个任务）
> OpenSpec change 建议名：`enable-xxl-job-scheduling`

---

## 一、做什么（目标）

把已就绪的 XXL-JOB Admin（3.4.2，端口 8099）接入服务端，落地三个真实调度任务：

1. **依赖与执行器**：父 POM 声明 `xxl-job-core` 版本；system/article/comment 三服务加依赖 + 执行器配置（端口 10000/10011/10012）。
2. **任务 A：ES 增量补偿同步**——消费 TASK-01 的 `es_sync_task` 本地消息表，重试失败项（与 TASK-01 契约对齐）。
3. **任务 B：文章阅读量回写**——阅读量从 Redis 缓冲定时落库 MySQL（需先改造 article 阅读量计数方式）。
4. **任务 C：操作日志归档**——MongoDB `operation_log` 按月归档到 MySQL 冷表。

## 二、为什么（背景与动机）

### 现状问题

| 问题 | 说明 |
|------|------|
| XXL-JOB"建了没用" | compose 已编排 xxl-job-admin，`xxl_job` 库 8 张表就绪，但**无任何服务集成 xxl-job-core**，无执行器、无任务 |
| 阅读量直写 DB | `ArticleServiceImpl` 用 `views = views + 1` 直接 SQL 自增，高并发下 MySQL 写压力大，且无法做"阅读量榜单"类时效统计 |
| 操作日志无归档 | `spring-cloud-common-mongo` 的 `OperationLogDoc` 持续写 `operation_log` 集合，长期膨胀，无冷存/归档机制 |
| ES 补偿无执行者 | TASK-01 的 `es_sync_task` 表需要定时扫描重试，缺调度载体 |

### 目标状态

```
system (执行器端口 10000) / article (10011) / comment (10012)
   └── xxl-job-core 依赖 + XxlJobConfig + @XxlJob 任务
XXL-JOB Admin (8099)
   ├── 执行器：sca-system / sca-article / sca-comment
   └── 任务：esSyncCompensate / viewCountFlush / operationLogArchive
```

## 三、怎么做（实施步骤）

### 步骤 0：前置确认

1. 确认 infra：`docker compose ps` 中 xxl-job healthy（Up 即可，无 healthcheck 属已知缺口）；`http://127.0.0.1:8099/` 用 admin/123456 可登录。
2. 确认执行器端口未被占用：system 10000 / article 10011 / comment 10012。
3. 用 **context7** 确认 `xxl-job-core` 3.4.2 与 Spring Boot 3.5 兼容性（XXL-JOB GitHub 官方 README 说明版本选择；3.x 支持 Boot 3）。
4. 确认 `03-nacos-config.sql` 中三服务配置可扩展（新增 `xxl.job.*`）。

### 步骤 1：依赖与版本

**父 POM** `spring-cloud-alibaba/pom.xml`：

```xml
<properties>
    <!-- 分布式任务调度 -->
    <xxl-job.version>3.4.2</xxl-job.version>
</properties>
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>com.xuxueli</groupId>
            <artifactId>xxl-job-core</artifactId>
            <version>${xxl-job.version}</version>
        </dependency>
    </dependencies>
</dependencyManagement>
```

**三服务 pom** 各加（不写版本号）：

```xml
<dependency>
    <groupId>com.xuxueli</groupId>
    <artifactId>xxl-job-core</artifactId>
</dependency>
```

### 步骤 2：执行器配置（每个服务一份）

**XxlJobConfig**（建议放各服务 `config` 包，或下沉到新建 `common-xxljob` 模块——二选一，**优先下沉 common** 避免三份重复，见"步骤 2.2"权衡）：

```yaml
xxl:
  job:
    admin:
      addresses: ${XXL_JOB_ADMIN_ADDRESSES:http://127.0.0.1:8099/}
    accessToken: ${XXL_JOB_ACCESS_TOKEN:}            # 与 Admin 端 accessToken 一致（默认空则两端都空）
    executor:
      appname: ${XXL_JOB_EXECUTOR_APPNAME:sca-system}   # 各服务不同
      address:
      ip:
      port: ${XXL_JOB_EXECUTOR_PORT:10000}              # system 10000 / article 10011 / comment 10012
      logpath: ${XXL_JOB_EXECUTOR_LOG_PATH:./logs/xxl-job/jobhandler}
      logretentiondays: 30
```

**XxlJobConfig 类**（`@Configuration` + `@Bean XxlJobSpringExecutor`，字段注入 `xxl.job.*` via `@Value`，禁止硬编码；`accessToken` 为空时两端一致即可）。

> 权衡：`spring-cloud-common` 现有 7 个子模块（core/web/mybatis/redis/satoken/dubbo/mongo）。XXL-JOB 是第 8 个横切能力，下沉 `spring-cloud-common-xxljob` 更符合"公共能力下沉"原则，但需同步更新父 POM modules、common/CLAUDE.md（TASK-04 会覆盖文档）。若想控制改动面，放各服务 config 包也可。**本任务建议**：新建 `spring-cloud-common-xxljob`（含 XxlJobConfig 自动装配 + 通用 Job 工具），业务任务放各服务。

### 步骤 3：任务 A——ES 增量补偿同步（依赖 TASK-01 的 `es_sync_task` 表）

放在 `spring-cloud-article`（表在 sca_system 库，article 服务同库）或独立 job 服务。**建议放 article 服务**（表归属 MySQL sca_system）。

```java
@Slf4j
@Component
public class EsSyncCompensateJob {
    // SELECT * FROM es_sync_task WHERE sync_status IN (0,2) AND retry_count < 5
    //   AND next_retry_time <= NOW() ORDER BY create_time LIMIT 100
    @XxlJob("esSyncCompensateHandler")
    public void compensate() {
        // 逐条重试：按 biz_type/biz_id 重新同步 ES（article → blog_article，comment → blog_comment）
        // 成功 → sync_status=1；失败 → retry_count+1，sync_status=2，记 last_error
        // 重试达上限 → 记录人工处理（日志 WARN，不阻塞任务）
    }
}
```

- 触发方式：XXL-JOB 调度（cron 如 `0 */5 * * * ?`，每 5 分钟）。
- **若 TASK-01 未同步完成**：本子任务可延后，先做任务 B/C；`es_sync_task` 表查询用 `@Select` 容忍表不存在（先 `EXISTS` 检查）或待 TASK-01 落地后再启用该 Handler。

### 步骤 4：任务 B——文章阅读量回写（需先改造计数方式）

**现状**：`ArticleServiceImpl` 阅读量是 `views = views + 1` 直写。

**改造**：
1. 阅读量计数改走 Redis：`article:views:{id}` 用 `INCR`（`spring-cloud-common-redis` 已有 RedisTemplate）。
2. 读接口（文章详情）返回 `views = Redis 值 + MySQL 落库值` 或直接读 Redis（未命中读 DB）。
3. XXL-JOB 任务 `viewCountFlushHandler`（放 article 服务，cron `0 0/10 * * * ?`）：
   - 扫描 Redis 中 `article:views:*` 的增量，批量 `UPDATE t_article SET views = views + delta`。
   - 建议用 `SCAN` 而非 `KEYS`（大数据量安全），处理完删 key 或减 delta。
4. 防并发：flush 与直写混合时用 `@DistributedLock`（common-redis 已有）保证同一 id 不重复回写。

> ⚠️ 这是三个任务里**工作量和风险最大**的（涉及阅读量口径变更）。若想控范围，可裁剪为：**保留直写，仅把"日志归档"和"ES 补偿"落地**，阅读量回写留待后续。请在任务执行时按团队节奏决定，本任务默认包含。

### 步骤 5：任务 C——操作日志归档

放 `spring-cloud-system`（持有 MySQL 冷表）或独立 job 服务。**建议放 system**。

1. **冷表**：MySQL `sca_system` 建按月分表 `biz_operation_log_YYYYMM`（结构对齐 `OperationLogDoc`：traceId/userId/username/module/action/requestMethod/requestUri/params/resultMsg/costMs/ip/createTime）。用 Flyway 迁移建表（或建视图 + 按月动态建表）。
2. **任务 `operationLogArchiveHandler`**（cron 如 `0 0 2 * * ?` 凌晨）：
   - 用 `MongoTemplate` 分页拉取 `operation_log` 中 `createTime < 上月` 的文档。
   - 批量插入 MySQL 冷表；成功后删除对应 Mongo 文档（**先插后删**，防丢数据）。
   - 记录归档批次日志（归档条数、耗时）。
3. 查询接口：提供冷表查询（如审核/审计查询走冷表），以证明冷表有消费方（避免"无消费方死代码"——这是《技术栈调整.md》反复强调的坑）。

### 步骤 6：Admin 控制台注册执行器 + 创建任务

1. 登录 `http://127.0.0.1:8099/`（admin/123456）。
2. **执行器管理**：新增 3 个执行器，AppName 与各服务 `xxl.job.executor.appname` 一致（`sca-system`/`sca-article`/`sca-comment`），注册方式选"自动注册"。
3. **任务管理**：为每个 Handler 创建任务，绑定对应执行器，配置 cron 与 Handler 名（`esSyncCompensateHandler`/`viewCountFlushHandler`/`operationLogArchiveHandler`）。
4. 手动"执行一次"验证。

### 步骤 7：Nacos 配置同步

在 `03-nacos-config.sql` 的三服务 yaml 增加 `xxl.job.*`（见步骤 2），改完重放快照（`00-总览` §4.4）。同步 `script/CLAUDE.md` .env 变量清单（如需要 `XXL_JOB_ACCESS_TOKEN`）。

### 步骤 8：验证

```bash
# 1. 服务启动日志：xxl-job register executor success
# 2. Admin 执行器列表出现 3 个在线执行器
# 3. 手动触发：
#    - esSyncCompensate（若 TASK-01 就绪）：es_sync_task 中 pending 被消费
#    - viewCountFlush：Redis 计数回写后 t_article.views 增加
#    - operationLogArchive：biz_operation_log_YYYYMM 有数据，operation_log 集合旧文档减少
# 4. 分片/失败重试：任务失败后 Admin 显示失败日志，重试次数 +1
```

## 四、验收标准

1. 三服务启动后 `xxl-job` 执行器自动注册，Admin 在线。
2. 三个 Handler 在 Admin 可手动触发且执行成功（任务 B/C 必须；任务 A 依赖 TASK-01 表，表存在则必须成功消费）。
3. 阅读量走 Redis 缓冲后定时落库，`t_article.views` 与 Redis 口径一致（若执行任务 B）。
4. `biz_operation_log_YYYYMM` 冷表有归档数据，`operation_log` 集合旧文档被清理且有消费查询。
5. `docker compose ps` 全 healthy；`03-nacos-config.sql` 含 `xxl.job.*` 配置。

## 五、风险与回滚

| 风险 | 说明 | 应对 |
|------|------|------|
| xxl-job-core 与 Boot 3.5 不兼容 | 3.4.2 若启动报 Servlet 冲突 | 步骤 0 context7 确认；必要时用官方推荐的兼容版本并同步改 compose 镜像版本 |
| 执行器端口冲突 | 多服务同机 + Dubbo QoS 端口冲突历史 | 按端口表分配；启动前 `netstat -ano | findstr 10000` |
| 阅读量口径漂移 | Redis 崩溃丢计数 | 接受一定丢失或加持久化策略；任务 B 用分布式锁防并发回写 |
| 归档重复/丢数据 | 先插后删时序 | 用 Mongo 文档 `_id` 做幂等（冷表记录 `mongo_id` 唯一键）；失败批次可重跑 |
| ES 补偿连表不存在 | TASK-01 未完成时 Handler 启动报错 | SQL 用表存在性检查或延迟启用该任务 |
| accessToken 不匹配 | Admin 与执行器不一致导致注册失败 | 两端一致（默认都空即可） |

**回滚**：移除 `xxl-job-core` 依赖与配置、删除 Admin 任务即可回到无调度状态；阅读量改造若影响面大可回退直写（改回 `views+1`）。

## 六、涉及文件清单

```
spring-cloud-alibaba/pom.xml                              （properties + dependencyManagement 加 xxl-job-core）
spring-cloud-common/spring-cloud-common-xxljob/           （新建：XxlJobConfig + AutoConfiguration.imports，若采用下沉方案）
  或 各服务 config/XxlJobConfig.java                       （若不新建 common 模块）
spring-cloud-system/pom.xml、article/pom.xml、comment/pom.xml  （+ xxl-job-core）
spring-cloud-article/src/main/java/                       （EsSyncCompensateJob、ViewCountFlushJob、阅读量 Redis 改造）
spring-cloud-article/src/main/resources/db/migration/     （如给冷表建表）
spring-cloud-system/src/main/java/                        （OperationLogArchiveJob、冷表查询）
spring-cloud-system/src/main/resources/db/migration/     （V1.1.0__create_biz_operation_log.sql，按月表或基础表）
Nacos 快照 script/sql/mysql/03-nacos-config.sql           （三服务加 xxl.job.*）
script/CLAUDE.md                                          （.env 变量清单）
```

## 七、OpenSpec change 建议

- 能力：新增 `xxl-job-integration`（执行器配置 + 三大任务能力）；`mongo-persistence` 增强（日志归档动作）。
- spec 要点：执行器 appname/端口/accessToken 契约、三任务触发与重试语义、阅读量 Redis 缓冲口径、日志归档幂等与冷表结构、`es_sync_task` 消费契约（与 TASK-01 共用）。
- 验收以"四、验收标准"为准。