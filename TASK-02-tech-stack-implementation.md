# TASK-02：技术栈用途落位（服务端改造）

> 状态：✅ 模块 A/B 已完成（PG 切换、Mongo 接入）；模块 C（ES）/D（XXL-JOB）已拆至 `todolist/01`、`todolist/02`，本文件留存作历史决策依据
> 前置：TASK-01（启用 Flyway）——comment 的 PG 方言迁移脚本已在 TASK-01 准备好
> 背景来源：《技术栈调整》推荐方案 A（docs/ 已删，本文件是唯一落位依据）

---

## 一、做什么（目标）

把已就位的基础设施（compose 7 件套 + PG/ES/MongoDB/XXL-JOB）真正接入服务端代码，实现各中间件"专库专用"：

| 中间件 | 应承载 | 现状 | 本任务动作 |
|--------|--------|------|-----------|
| PostgreSQL | 评论库（`sca_comment`） | comment 服务数据源**仍是 MySQL `sca_system`**（已核实 Nacos 配置） | comment 数据源切 PG + 启用 Flyway |
| MongoDB | 操作日志 / 行为埋点 / 文章草稿箱（`sca_log`） | 未接入 | 日志/埋点写入 MongoDB，草稿箱改造 |
| Elasticsearch | 文章+评论全文检索（ik 分词） | 未接入 | 数据同步 + 搜索接口 |
| XXL-JOB | ES 增量同步 / 回写阅读量 / 归档 | 未接入 | 调度任务（可选分批） |

## 二、为什么

- 基础设施层（`adjust-tech-stack-usage` 变更）已完成：compose 编排了 PG/ES/Mongo/XXL-JOB 7 件套，`script/sql/` 建好了 `sca_comment`、`sca_log` 等库，但**服务端还在用 MySQL 单库**，中间件"建了没用"。
- 落位后各库职责清晰：MySQL 只存业务主数据（auth/system/article），PG 存评论，MongoDB 存日志/埋点/草稿，ES 做检索，避免单库膨胀、发挥各库专长。

## 三、怎么做

### 模块 A：comment 服务迁移 PostgreSQL（最优先，衔接 TASK-01）

**现状**：`spring-cloud-comment` 数据源 = `jdbc:mysql://127.0.0.1:3306/sca_system`（Nacos 配置）；PG 的 `sca_comment` 库已由容器建好（空表）。

**步骤**：
1. **Nacos 配置**（`sca-dev` 命名空间 `spring-cloud-comment.yaml`）：
   ```yaml
   spring:
     datasource:
       url: jdbc:postgresql://127.0.0.1:5432/sca_comment?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai
       driver-class-name: org.postgresql.Driver
       username: postgres
       password: ${POSTGRES_PASSWORD}
     flyway:
       enabled: true        # TASK-01 中保持 false，这里切数据源后置 true
   ```
2. **pom 加驱动**：`org.postgresql:postgresql`（版本由 BOM 管理，不写版本号）。
3. **启用 Flyway**：TASK-01 已把 `V1.0.0__init_comment_tables.sql` 改成 PG 方言，此处直接把 `spring.flyway.enabled` 置 `true`。
4. **代码兼容性检查**：
   - MyBatis-Plus 在 PG 上的分页/雪花 ID 兼容（`LIMIT/OFFSET` PG 原生支持，MyBatis-Plus 分页插件自动适配）。
   - 实体/XML 中若有用 MySQL 私有函数（`IFNULL`→`COALESCE`、`DATE_FORMAT`→`TO_CHAR`）需改为标准 SQL（见 `spring-cloud-services/CLAUDE.md` §7.3）。
5. **验证**：`sca_comment` 库表由 comment 服务启动时 Flyway 建出；评论 CRUD 走 PG。

### 模块 B：MongoDB 接入（日志 / 埋点 / 草稿箱）

**现状**：`sca_log` 库三集合已由容器建好（`operation_log` / `behavior_trace` / `article_draft`），服务端未接。

**步骤**：
1. **公共依赖**：在 `spring-cloud-common` 相关模块加 `spring-boot-starter-data-mongodb`（版本由 BOM 管理）。
2. **操作日志**（`operation_log`）：
   - `spring-cloud-common-web` 的操作日志切到 MongoDB（当前若落 MySQL 则迁移）。
   - 用 `MongoTemplate` 写 `OperationLog` 文档，字段对齐 `script/sql/mongodb/01-init-collections.js` 的索引设计（`createTime` 索引）。
3. **行为埋点**（`behavior_trace`）：网关/认证中心埋点写入，字段对齐（`eventType` + `createTime` 复合索引）。
4. **文章草稿箱**（`article_draft`）：article 服务草稿保存从 MySQL 业务表切到 MongoDB 集合（`authorId` + `updateTime` 索引）。
5. **验证**：`mongosh` 查询三集合有数据；`show indexes` 与 init 脚本一致。

### 模块 C：Elasticsearch 全文检索（ik 分词）

**现状**：ES 容器已就绪（ik 插件已装），未接入。

**步骤**：
1. **依赖**：article/comment 服务加 `spring-boot-starter-data-elasticsearch` 或 `elasticsearch-rest-client`（版本由 BOM 管理）。
2. **索引设计**：
   - article 索引：title/body 用 ik 分词（`ik_max_word`），映射对齐字段。
   - comment 索引：content 用 ik 分词。
3. **数据同步**：
   - 全量：首次启动建索引 + 拉取 MySQL/PG 数据全量灌入。
   - 增量：借助 XXL-JOB 定时增量同步（见模块 D），或代码内写库后双写 ES（选择其一，建议 XXL-JOB 增量，避免双写一致性成本）。
4. **搜索接口**：`GET /api/articles/search?keyword=`、`GET /api/comments/search?keyword=`，返回高亮片段。
5. **验证**：`_analyze` 中文分词正常；搜索"博客"能命中中文文章。

### 模块 D：XXL-JOB 调度任务（可选，可拆分）

**现状**：`xxl-job-admin` 容器已就绪，`xxl_job` 库已建。

**步骤**：
1. 各服务加 `xxl-job-core` 依赖（版本统一声明在父 POM）。
2. 配置执行器（端口见根 CLAUDE.md §5.1：system 10000 / article 10011 / comment 10012）与 admin 地址。
3. 落地任务：
   - ES 增量同步（模块 C 的增量侧）。
   - 文章阅读量定时回写（Redis 计数 → MySQL 落盘）。
   - 操作日志归档（MongoDB 冷数据归档）。
4. **验证**：`http://127.0.0.1:8099/` 登录，任务可手动触发执行成功。

## 四、验收标准

1. **comment**：`sca_comment` 库表由 comment 服务 Flyway 建成；评论功能全链路走 PG；`sca_system` 不再承载评论数据。
2. **MongoDB**：操作日志/行为埋点/文章草稿分别写入 `sca_log` 三集合，索引与 init 脚本一致。
3. **ES**：中文关键词搜索命中正确文档，返回高亮片段；ik 分词生效。
4. **XXL-JOB**（若做）：增量同步任务可按调度执行，阅读量回写正确。
5. `docker compose ps` 7 服务 healthy；各服务启动无数据源/方言报错。

## 五、风险与注意事项

| 风险 | 应对 |
|------|------|
| comment 切 PG 后，历史评论数据在 MySQL `sca_system` | 若需保留历史数据，先做数据迁移（TASK-02 前确认是否需要）；否则从零开始 |
| 方言兼容遗漏（`IFNULL`/`DATE_FORMAT` 等 MySQL 私有函数） | 按 `spring-cloud-services/CLAUDE.md` §7.3 逐处检查，用标准 SQL |
| 双写一致性（写库 + 写 ES）难保证 | 优先选"写库 + XXL-JOB 增量同步"，避免代码双写 |
| 草稿箱从 MySQL 迁 MongoDB 影响在读接口 | 草稿读取接口同步改造，先读迁移期双读 |
| 模块 B/C/D 工作量大 | 允许按 A→B→C→D 分阶段交付，每阶段独立验收 |

## 六、涉及文件（示意）

```
spring-cloud-comment/pom.xml                        （+ postgresql driver）
Nacos: spring-cloud-comment.yaml                    （数据源 → PG、flyway.enabled=true）
spring-cloud-common-web                             （操作日志 → MongoDB）
spring-cloud-common-redis 或新增 common-mongo        （Mongo 依赖/模板）
spring-cloud-article                                （草稿箱 → MongoDB、ES 搜索、XXL-JOB）
spring-cloud-comment                                （ES 搜索、XXL-JOB）
spring-cloud-system                                （阅读量回写等 XXL-JOB 任务）
spring-cloud-alibaba/pom.xml                        （xxl-job-core 版本统一声明）
```

---

## 附：与本任务相关的记忆

- 技术栈落位方向（方案 A）：文章留 MySQL、评论迁 PG、MongoDB 做日志/埋点/草稿箱、ES 检索、XXL-JOB 调度。

> 本文件为规划文档，执行时以实际代码为准；细节如有出入，先核实再动手。