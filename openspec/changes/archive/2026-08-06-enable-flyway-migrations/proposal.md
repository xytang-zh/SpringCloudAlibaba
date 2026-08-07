## Why

当前各业务表的创建依赖容器 initdb 脚本（`script/sql/mysql/04-05`、`script/sql/postgres/01`），而各服务 `src/main/resources/db/migration/` 下已有迁移脚本却**没有任何服务声明 Flyway 依赖**，注释也写明"未启用"。这与"各微服务用 Flyway 管理自己的表"的架构目标相悖；同时现有迁移脚本存在历史遗留：system 的 admin 密码是 BCrypt（后端 PasswordEncoder 用 Argon2id，无法校验）、comment 脚本是 MySQL 方言（目标库为 PostgreSQL，见 TASK-02）。

## What Changes

- `spring-cloud-system`、`spring-cloud-article` 服务 `pom.xml` 增加 `flyway-core` + `flyway-mysql` 依赖（版本由 Spring Boot BOM 管理，不写 `<version>`），启动时自动执行迁移建表。
- `spring-cloud-comment` 服务增加 `flyway-core` + `flyway-database-postgresql` 依赖，但 Nacos 配置 `spring.flyway.enabled: false`（避免 PG 方言脚本在 MySQL 上执行，TASK-02 切 PG 后置 `true`）。
- Nacos 业务配置（单一数据源 `script/sql/mysql/03-nacos-config.sql` 快照）为 system/article/comment 三个服务级配置增加 `spring.flyway` 段（`enabled`、`baseline-on-migrate: true`）。
- **修正迁移脚本**：
  - system `V1.0.0__init_system_tables.sql`：admin 初始密码 BCrypt → Argon2id（与容器脚本 `$argon2id$...` 一致）；**移除 `portal_content` 表段**（公开内容表归 article 域）。
  - article 迁移：新增 `portal_content` 建表（取自 `05-spring-cloud-article.sql` 的 DDL）。
  - comment `V1.0.0__init_comment_tables.sql`：MySQL 方言改写为 PG 方言（`DATETIME→TIMESTAMP`、列注释换 `COMMENT ON COLUMN`、去 `utf8mb4`），对齐 `script/sql/postgres/01` 写法。
- **script/sql 清理**：删除 `04-spring-cloud-system.sql`、`05-spring-cloud-article.sql`；`01-spring-cloud-comment.sql` 精简为只建库；`docker-compose.yml` 同步移除 04/05 两行逐文件挂载。
- **文档同步**：`script/CLAUDE.md` 更新"业务表归属现状"；`script-directory` spec 移除业务建表 Scenario。

## Capabilities

### New Capabilities

- `flyway-migrations`: 定义 system/article 服务启动时自动执行 Flyway 迁移建表、comment 服务先备好 PG 方言脚本但保持禁用、以及迁移脚本内容（admin 密码 Argon2id、comment PG 方言）的行为契约。

### Modified Capabilities

- `script-directory`: 移除业务建表脚本（04/05）与 PG 建表脚本的 Requirement/Scenario，改为只保留基础设施脚本；同步 compose 挂载清单。

## Impact

- **后端模块**：
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/pom.xml`
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-article/pom.xml`
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-comment/pom.xml`
  - `spring-cloud-system/src/main/resources/db/migration/V1.0.0__init_system_tables.sql`
  - `spring-cloud-article/src/main/resources/db/migration/V1.0.0__init_article_tables.sql`（新增 `portal_content` 段）
  - `spring-cloud-comment/src/main/resources/db/migration/V1.0.0__init_comment_tables.sql`
- **基础设施/脚本**：`script/sql/mysql/04-spring-cloud-system.sql`（删）、`script/sql/mysql/05-spring-cloud-article.sql`（删）、`script/sql/postgres/01-spring-cloud-comment.sql`（精简）、`script/docker/docker-compose.yml`（挂载列表）、`script/sql/mysql/03-nacos-config.sql`（flyway 配置段）。
- **文档/spec**：`script/CLAUDE.md`、`openspec/specs/script-directory/spec.md`。
- **依赖**：新增 Flyway 依赖（BOM 管理，无版本号）；不改父 POM。

## Non-goals

- **TASK-02 范围**：comment 服务数据源切换 PostgreSQL、MongoDB 日志/埋点/草稿箱接入、Elasticsearch 全文检索、XXL-JOB 调度任务 — 均不在本变更内。
- **auth 服务迁移**：auth 无独立表，不新增迁移脚本（`sys_user`、`sys_oauth2_client` 归 system 服务管理）。
- **历史数据迁移**：已初始化环境改 V1.0.0 内容导致的 checksum 不匹配，通过清卷重建（`down -v`）解决，不保留旧数据。
- **批量刷新 admin 密码**：仅修正 V1.0.0 初始化脚本，不处理已存在数据库中的存量密码。