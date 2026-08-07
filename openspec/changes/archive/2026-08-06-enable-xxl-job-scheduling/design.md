## Context

现状（见 proposal.md — Why）：XXL-JOB Admin 3.4.2 已随 compose 就绪（`xxl_job` 库 8 表已初始化，端口 8099），但无任何服务集成 xxl-job-core。三个调度诉求均无载体：article 阅读量在 `ArticleServiceImpl.detail()` 用 SQL 直增 `views = views + 1`（Spring Cloud Services CLAUDE.md §7.3 已要求"阅读量必须走 Redis 计数 + 定时回写，禁止直接 UPDATE MySQL"，当前实现违反该规范）；`operation_log` 集合只写不归档；TASK-01 的 `es_sync_task` 表缺补偿执行者。

关键约束：
- 后端红线：`@Autowired` 字段注入禁止（必须构造器注入）、`throw new RuntimeException`/`catch (Exception e)` 禁止、`Executors.newXxx` 禁止、父 POM 统一版本。
- 缓存 Key 规范：`spring-cloud:{service}:{biz}:{id}`。阅读量计数 Key 采用 `spring-cloud:article:views:{id}`（对齐 CLAUDE.md，而非 todolist 简写 `article:views:{id}`）。
- 公共能力下沉原则：XXL-JOB 执行器配置属横切能力，下沉 `spring-cloud-common-xxljob`（common 现 7 个子模块：core/web/mybatis/redis/satoken/dubbo/mongo）。
- 验收以 todolist/02 §四 为准；`es_sync_task` 表由 TASK-01 Flyway 创建，本 change 只读不建。

## Goals / Non-Goals

**Goals:**
- 三服务可作为独立执行器自动注册到 Admin，任务可在 Admin 手动触发。
- 三个 `@XxlJob` 任务落地：ES 增量补偿（容忍表缺失）、阅读量 Redis 缓冲回写、操作日志按月归档。
- 阅读量口径改造后，`t_article.views` 与 Redis 缓冲口径一致，消除 SQL 直增。
- 冷表 `biz_operation_log_YYYYMM` 有数据且 system 提供冷表查询消费方。

**Non-Goals:**
- 不实现 ES 索引定义/全量灌入/搜索 API（TASK-01 范围）。任务 A 的"重新同步 ES"动作经接口注入，TASK-01 落地即生效。
- 不引入 ShardingSphere 按时间分片路由（冷表按月动态建表代替，避免 sharding 配置复杂度）。
- 无前端改动；Admin 控制台手工注册执行器/建任务为运维步骤（tasks 中人工操作）。
- 不调整 xxl-job-core 版本兼容性结论——实施时用 context7 核实 3.4.2 与 Boot 3.5 兼容性，必要时任务内调整（不影响契约）。

## Decisions

### D1：新建 `spring-cloud-common-xxljob` 公共子模块（用户确认）

执行器配置属横切能力，下沉公共模块，三服务声明依赖即可自动装配 `XxlJobSpringExecutor`，避免三份重复 XxlJobConfig。

- **替代方案**：各服务 config 包各写一份 XxlJobConfig——改动面小但三份重复，违背"公共能力下沉"原则，否决。
- **实现**：模块含 `XxlJobAutoConfiguration`（`@ConditionalOnClass(XxlJobSpringExecutor.class)` + `@ConditionalOnProperty(prefix="xxl.job", name="enabled", havingValue="true", matchIfMissing=true)`），`@Value` 注入 `xxl.job.*`，构建 `XxlJobSpringExecutor` Bean；`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 登记。通用 Job 工具（如 JSON 序列化、日志）一并下沉。

### D2：执行器配置经 Nacos 注入，accessToken 默认空

配置放 Nacos 快照（`03-nacos-config.sql` 三服务 yaml），经 `${ENV:default}` 占位符注入，禁止硬编码。accessToken 两端一致（默认空，Admin 与执行器都不配 token）。

```
xxl.job.admin.addresses      = ${XXL_JOB_ADMIN_ADDRESSES:http://127.0.0.1:8099/}
xxl.job.accessToken          = ${XXL_JOB_ACCESS_TOKEN:}
xxl.job.executor.appname     = sca-system / sca-article / sca-comment
xxl.job.executor.port        = 10000 / 10011 / 10012
xxl.job.executor.logpath     = ${XXL_JOB_EXECUTOR_LOG_PATH:./logs/xxl-job/jobhandler}
xxl.job.executor.logretentiondays = 30
```

### D3：任务 A（ES 增量补偿）放 article，接口隔离同步动作

文章与 `es_sync_task` 表均属 MySQL `sca_system` 库，article 服务同库，任务放 article。`EsSyncCompensateJob` 扫描 `sync_status IN (0,2) AND retry_count < 5`（限制 `next_retry_time <= NOW()`，`LIMIT 100`），逐条调用 `EsSyncReporter` 接口重试同步。

- **表缺失容忍**：SQL 前先 `SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_name='es_sync_task'`，不存在则 `log.info` 跳过并 return；存在才执行补偿。表存在 ⟹ TASK-01 已落地 ⟹ `EsSyncReporter` 真实实现被注入，依赖自洽。
- **状态流转**：成功 → `sync_status=1`；失败 → `retry_count+1`、`sync_status=2`、写 `last_error`；达上限（5）→ 置人工处理标记（`sync_status=3` 或日志 WARN），不阻塞任务。
- cron：`0 */5 * * * ?` 每 5 分钟。

### D4：任务 B（阅读量回写）改 Redis 缓冲 + 定时落库（用户确认完整执行）

- **计数**：`detail()` 不再 SQL 直增，改为 `redisTemplate.opsForValue().increment("spring-cloud:article:views:" + id)`（key 设 TTL 防止陈旧 key 堆积，如 24h + 随机 ±10%）。
- **口径**：详情返回 `views = article.getViews() + redisIncrement`（Redis 值 + MySQL 已落库值）。
- **落库**：`ViewCountFlushJob` 用 `SCAN`（禁止 `KEYS`）遍历 `spring-cloud:article:views:*`，对每个 key 用 `@DistributedLock`（key=`spring-cloud:article:views:flush:{id}`）保护"getAndDelete 增量 → `UPDATE t_article SET views = views + delta`"的原子性，防止并发重复回写导致计数翻倍。
- cron：`0 0/10 * * * ?` 每 10 分钟。
- **风险量化**：Redis 崩溃丢失 flush 间隔内增量，接受（配置 TTL 降风险）；flush 用 getAndDelete 保证增量不重复累加。

### D5：任务 C（日志归档）放 system，冷表按月分表（用户确认按月分表）

- **冷表**：`biz_operation_log_YYYYMM`，字段对齐 `OperationLogDoc`（traceId/userId/username/module/action/requestMethod/requestUri/params/resultMsg/costMs/ip/createTime），额外加 `id`（雪花）与 `mongo_id`（源文档 `_id`，唯一键幂等）。
- **建表**：Flyway `V1.2.0__create_biz_operation_log_template.sql` 建基础结构模板（当月表）；任务运行时 `CREATE TABLE IF NOT EXISTS biz_operation_log_{mm}` 动态建当月表（见 §Migration）。不引入 ShardingSphere 时间分片（当前 system 未启用 sharding，动态建表更简单可验证）。
- **归档流程**：`OperationLogArchiveJob` 用 `MongoTemplate` 分页拉取 `operation_log` 中 `createTime < 上月` 文档（含 `_id`），批量插入冷表（`ON DUPLICATE KEY UPDATE` 幂等 / 唯一键 `mongo_id`），全部成功后删除对应 Mongo 文档（先插后删）。
- **消费方**：system 提供 `GET /system/operation-logs/archived?page=&size=&month=YYYYMM` 冷表分页查询，`@SaCheckPermission` 校验，证明冷表有消费方。
- cron：`0 0 2 * * ?` 凌晨 2 点。

### D6：Admin 注册与任务创建为运维步骤

执行器走"自动注册"（服务启动即注册），无需手工配置地址；任务在 Admin 手工创建（tasks 中明确人工操作步骤与邮件/告警配置可选）。

## Risks / Trade-offs

- **xxl-job-core 3.4.2 与 Boot 3.5 兼容性** → 实施步骤 0 用 context7 核实；3.x 官方支持 Boot 3，若启动报 Servlet 冲突则按官方推荐版本调整并同步 compose 镜像版本。
- **任务 A 依赖 TASK-01** → 表存在性检查 + `EsSyncReporter` 接口隔离；TASK-01 未落地时任务跳过不失败，落地后自动生效。
- **阅读量口径漂移/Redis 崩溃丢计数** → flush 用 getAndDelete 保证增量不重复累加；Redis key 设 TTL；接受 flush 间隔内增量丢失（个人博客可接受）。回滚：改回 SQL 直增。
- **归档重复/丢数据** → 冷表 `mongo_id` 唯一键 + `ON DUPLICATE KEY UPDATE` 幂等；先插后删时序；失败批次可重跑。
- **执行器端口冲突** → 按端口表分配（10000/10011/10012），启动前 `netstat -ano | findstr <port>` 检查。
- **accessToken 不匹配导致注册失败** → 两端一致（默认都空），Nacos 配置单一数据源同步。

## Migration Plan

1. **部署**：父 POM 加 `xxl-job-core` 3.4.2 与 `spring-cloud-common-xxljob` 依赖 → 新建 common-xxljob 模块 → 三服务加依赖 + Nacos yaml 加 `xxl.job.*` → 重放 `03-nacos-config.sql` → 启动三服务验证执行器在线 → 手工在 Admin 注册执行器/建任务 → 手动触发验证。
2. **冷表模板**：system Flyway `V1.2.0` 建当月基础表；任务动态建后续月份表。
3. **阅读量回滚**：若改造影响面大，改回 `views = views + 1` 直增（回退 Redis 改造），删除对应 flush 任务即可。
4. **整体回滚**：移除 common-xxljob 依赖与配置、删除 Admin 任务，回到无调度状态。

## Open Questions

- 任务 A 重试同步的"ES 写入动作"由 `EsSyncReporter` 接口承载，TASK-01 落地时注入实现；当前预留接口 + 空实现（或 TASK-01 提供）。实施时如 TASK-01 已并行落地，直接注入真实实现。
- 冷表查询是否需要按时间范围（from/to）而非仅 month 参数——实施时按审计查询实际需求微调参数，不影响契约。