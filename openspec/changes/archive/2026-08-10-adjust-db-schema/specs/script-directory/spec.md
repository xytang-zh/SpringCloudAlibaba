## MODIFIED Requirements

### Requirement: 初始化脚本目标数据库

与 Nacos 相关的自动初始化脚本 SHALL 显式作用于 `nacos` 库：`script/sql/mysql/02-nacos-schema.sql` SHALL 以 `USE nacos;` 开头，`script/sql/mysql/03-nacos-config.sql` SHALL 以 `USE nacos;` 开头。任一脚本 SHALL 不依赖数据库连接默认库来隐式确定目标库。业务库 SHALL 按以下方式创建：MySQL 容器首次启动 SHALL 自动创建 `spring-cloud-system` 与 `spring-cloud-blog` 两个业务库（经 compose 环境变量或 mysql 初始化脚本）；PostgreSQL 容器首次启动 SHALL 自动创建 `spring-cloud-comment` 库（经 `script/sql/postgres/01-spring-cloud-comment.sql`）。业务表 SHALL 由各服务 Flyway 迁移创建，业务建表脚本 SHALL 不再存在于本目录。

#### Scenario: Nacos 建表落在 nacos 库

- **WHEN** 检查 `script/sql/mysql/02-nacos-schema.sql` 与 `03-nacos-config.sql`
- **THEN** 两者均以 `USE nacos;` 开头，Nacos 表（`config_info`、`tenant_info` 等）与配置数据均写入 `nacos` 库

#### Scenario: 业务库按模块创建

- **WHEN** MySQL 与 PostgreSQL 容器首次启动
- **THEN** MySQL 创建 `spring-cloud-system`、`spring-cloud-blog` 两库，PostgreSQL 创建 `spring-cloud-comment` 库

#### Scenario: 业务表不再由容器脚本创建

- **WHEN** 检查 `script/sql/mysql/` 与 `script/sql/postgres/`
- **THEN** 不存在 `04-`/`05-` 业务建表脚本，`01-spring-cloud-comment.sql` 仅包含 `CREATE DATABASE spring-cloud-comment` 建库语句不再包含建表语句，业务表由各服务在启动时通过 Flyway 创建