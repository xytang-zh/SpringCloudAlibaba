## Why

基础设施现状存在多处不一致：PG 评论库名 `spring-cloud-comment` 与服务名（`spring-cloud-blog`）不符；MongoDB 全部集合集中在 `sca_log` 单库，无法按服务隔离；容器名前缀 `sca-` 与项目命名（blog 系）不符；建表由各服务 Flyway 管理，与「script 目录统一管理基础设施脚本」的定位冲突；数据卷用 Docker 命名卷，数据散落不易迁移备份。需要一次统一：库名=服务名、初始化全交 Docker、数据目录可落盘。

## What Changes

- **PG 库改名**：`spring-cloud-comment` → `spring-cloud-blog`（服务名，与 MySQL 侧 blog 库在各自引擎内同名），blog 服务 comment 数据源 URL 同步。**BREAKING**。
- **MongoDB 按库拆分**：新增共享库 `spring-cloud-common`（日志/埋点就近写入、跨服务共享）承载 `common_operation_log`、`common_behavior_trace`；`spring-cloud-blog` 库承载 `blog_article_draft`、`blog_article_browse_history`；文档类与集合名同步改名。**BREAKING**。
- **容器与编排改名**：`container_name` 前缀 `sca-` → `blog-`；compose `name: sca-infra` → `blog-basis`。
- **初始化全交 Docker**：停用各服务 Flyway（system 关闭 `flyway.enabled`、移除 blog 的 `BlogFlywayConfig` 双 Flyway 及 flyway 依赖）；system/blog 全部建表脚本移入 `script/sql/{mysql,postgres}/` 由 docker-initdb 执行；`seed.sql` 并入 docker init 自动执行。
- **数据目录落盘**：全部状态容器（mysql/redis/postgres/elasticsearch/mongodb/minio/nacos/xxl-job）改 bind mount 到 `script/docker/data/{服务名}/`，`.gitignore` 忽略 data 目录。
- **说明**：Mongo 库名在「服务名四选一」约束基础上新增 `spring-cloud-common` 共享库（用户决策：操作日志/行为埋点不单独归属某服务，就近写入公共库）。

## Capabilities

### New Capabilities

- `docker-managed-db-init`: 数据库初始化（建库/建表/种子）全部由 Docker 编排执行，服务停用 Flyway 迁移。

### Modified Capabilities

- `infra-orchestration`: 容器命名前缀、compose stack 名、数据卷 bind mount、初始化脚本编排方式。
- `mongodb-collections`: MongoDB 拆分为 `spring-cloud-common`（日志/埋点）与 `spring-cloud-blog`（草稿/浏览历史）两库，集合改名。
- `comment-postgres`: 评论库更名 `spring-cloud-blog`。
- `script-directory`: 业务建表脚本由各服务迁移目录（Flyway）移入 `script/sql/` docker initdb 目录。
- `project-structure`: 数据库与 Mongo 库归属同步（PG 库名、Mongo common/blog 库）。

## Impact

- **编排**：`script/docker/docker-compose.yml`（容器名/stack/挂载/数据卷）、`script/docker/data/`（新增 bind mount 目录 + README）、`.gitignore`
- **SQL/JS**：`script/sql/mysql/`（新增 system/blog 建表脚本、seed 并入）、`script/sql/postgres/`（建库改名 + 建表脚本移入）、`script/sql/mongodb/01-init-collections.js`（拆库 + 集合改名）
- **Nacos 配置**：blog 服务 comment 数据源 URL、auth/system/blog 三处 mongo URI、system 的 flyway 配置移除
- **后端代码**：`spring-cloud-system`（flyway 配置/依赖移除）、`spring-cloud-blog`（`BlogFlywayConfig` 移除、mongo 文档写入）、`spring-cloud-auth`（行为埋点写入目标）、`spring-cloud-common-mongo`（文档 `@Document` 集合名、`MongoLogWriter` 方法）
- **文档**：`script/CLAUDE.md`、仓库根 `CLAUDE.md`、子模块 CLAUDE.md 中容器名/库名引用

## Non-goals

- 不迁移存量数据（清卷重建 + docker init 建库建表 + seed 自动执行）
- 不改变 Nacos / XXL-JOB 自身库（`nacos` / `xxl_job`）表结构
- 不改业务表结构（仅换建表位置与库归属）
- 不处理 Sentinel / TDengine / KKFileView 等未编排组件
- 不处理按月动态表 `system_operation_log_YYYYMM` 的预建（模板表由 docker 建，后续月份仍由 XXL-JOB 动态创建）