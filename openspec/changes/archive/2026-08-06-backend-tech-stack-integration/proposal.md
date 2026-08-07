## Why

基础设施层（`adjust-tech-stack-usage` 变更）已就位 compose 7 件套与 PG/MongoDB 建库脚本，但服务端仍全部使用 MySQL 单库 `sca_system`：comment 数据源仍是 MySQL、操作日志仅打日志不落库、行为埋点不存在、文章草稿仍存于 `t_article` 状态字段。中间件"建了没用"，各库职责未落实。本次把服务端代码接入 PostgreSQL 与 MongoDB，落实"专库专用"。

## What Changes

- **comment 服务数据源切 PostgreSQL**（模块 A）：`spring-cloud-comment` 数据源由 MySQL `sca_system` 切换为 PG `sca_comment`，启用 Flyway 由服务启动建表；`t_comment`/`t_comment_like` 的 CRUD 走 PG；实体/XML 中 MySQL 私有函数改为标准 SQL。
- **新增 `spring-cloud-common-mongo` 公共子模块**（模块 B 基建）：下沉 MongoDB 公共能力（`MongoTemplate` 配置、三集合文档 POJO、读写封装），父 POM 与 `spring-cloud-common` 聚合声明。
- **操作日志落 MongoDB**：`spring-cloud-common-web` 的 `OperationLogAspect` 由"仅日志输出"升级为"异步写入 `sca_log.operation_log`"，字段对齐 `mongodb-collections` 契约（含 `createTime` 索引）。
- **新增行为埋点**：网关/认证中心在登录、登出等关键事件写入 `sca_log.behavior_trace`（`eventType` + `createTime` 复合索引）。
- **文章草稿箱完整迁移 MongoDB**（模块 B）：article 服务草稿由 `t_article` 表 `status=1` 状态迁移至 `sca_log.article_draft` 集合（`authorId` + `updateTime` 复合索引）；"我的草稿"读取、草稿保存、发布时回写 MySQL `t_article` 全链路改造。
- **Nacos 配置同步**：`script/sql/mysql/03-nacos-config.sql` 快照更新 comment 数据源为 PG、article 增加 MongoDB 连接、common-mongo 相关配置。

## Capabilities

### New Capabilities

- `comment-pg-datasource`: comment 服务数据源切换 PostgreSQL 的服务端行为契约——数据源配置、Flyway 启用建表、评论 CRUD 走 PG、方言兼容。
- `mongo-persistence`: 服务端 MongoDB 持久化契约——common-mongo 子模块能力、操作日志/行为埋点/文章草稿箱三路写入与读取行为。

### Modified Capabilities

（无。`comment-postgres` 与 `mongodb-collections` 为基础设施建表契约已满足，本次服务端接入属新行为契约。）

## Impact

- **模块**：
  - `spring-cloud-alibaba/pom.xml`（dependencyManagement 增加 `spring-cloud-common-mongo` 内部依赖）
  - `spring-cloud-common/pom.xml`（modules 增加 mongo 子模块）
  - `spring-cloud-common/spring-cloud-common-mongo`（新建）
  - `spring-cloud-common/spring-cloud-common-web`（操作日志写 MongoDB）
  - `spring-cloud-services/spring-cloud-comment`（数据源切 PG、pom 加 postgresql 驱动）
  - `spring-cloud-services/spring-cloud-article`（草稿箱迁 MongoDB）
  - `spring-cloud-gateway` / `spring-cloud-auth`（行为埋点写入）
  - `script/sql/mysql/03-nacos-config.sql`（comment/article/mongo 配置同步）
- **依赖**：`org.postgresql:postgresql`、`spring-boot-starter-data-mongodb`（均由 Spring Boot BOM 管版本，不写版本号）
- **前置依赖**：TASK-01（启用 Flyway，单独先行）——comment 服务需已有 `flyway-core + flyway-database-postgresql` 依赖与 PG 方言 `V1.0.0__init_comment_tables.sql`；本 change 模块 A 在其基础上完成数据源切换与 `flyway.enabled=true`。

## Non-goals

- **TASK-01（Flyway 启用）**：flyway 依赖添加、PG 方言迁移脚本改写、`script/sql` 业务建表脚本清理，均单独先行完成，不在本 change 内。
- **Elasticsearch 全文检索**（TASK-02 模块 C）：文章/评论索引、ik 分词、搜索接口，留待后续 change。
- **XXL-JOB 调度**（TASK-02 模块 D）：ES 增量同步、阅读量回写、日志归档，留待后续 change。
- **前端改动**：本次无前端代码变更。