## Purpose

定义各业务微服务通过 Flyway 在启动时自动执行 `db/migration` 迁移脚本建表的行为契约，使业务表归属从容器 initdb 脚本移交为各服务自主管理，并修正迁移脚本中的历史遗留（admin 密码算法、comment 方言、portal_content 归属）。

## ADDED Requirements

### Requirement: 业务服务启动时自动执行 Flyway 迁移

`spring-cloud-system` 与 `spring-cloud-article` 服务 SHALL 声明 Flyway 依赖（`flyway-core` + `flyway-mysql`，版本由 Spring Boot BOM 管理，不写 `<version>`），并在启动时 SHALL 自动执行 `src/main/resources/db/migration/` 下的迁移脚本，完成建表与初始化数据写入；迁移失败的场景 SHALL 阻止服务启动完成（Flyway 默认 fail-fast）。

#### Scenario: system 服务启动自动建表

- **WHEN** 清卷重建后启动 `spring-cloud-system` 服务
- **THEN** 启动日志出现 Flyway 迁移成功输出，`sca_system` 库中的 `sys_user`、`sys_role`、`sys_menu` 等表由迁移脚本 `V1.0.0`/`V1.1.0` 建成，且表中存在初始超级管理员 `admin`

#### Scenario: article 服务启动自动建表

- **WHEN** 清卷重建后启动 `spring-cloud-article` 服务
- **THEN** 启动日志出现 Flyway 迁移成功输出，`sca_system` 库中的 `t_article`、`t_like_record`、`t_favorite`、`t_column`、`t_column_subscribe` 与 `portal_content` 表由迁移脚本建成

#### Scenario: 迁移脚本由服务而非容器执行

- **WHEN** 检查 `script/sql/mysql/` 目录与 MySQL 容器 `docker-entrypoint-initdb.d` 挂载
- **THEN** 不存在 `04-spring-cloud-system.sql`、`05-spring-cloud-article.sql` 两个业务建表脚本，业务表不再由容器 initdb 创建

### Requirement: comment 服务预置 PG 方言迁移但保持禁用

`spring-cloud-comment` 服务 SHALL 声明 `flyway-core` + `flyway-database-postgresql` 依赖，但其迁移脚本 SHALL 为 PostgreSQL 方言（`TIMESTAMP`、`COMMENT ON COLUMN`、去掉 `utf8mb4`），且 SHALL 在其数据源切换为 PostgreSQL 之前保持 `spring.flyway.enabled: false`，不执行迁移。

#### Scenario: comment 迁移脚本为 PG 方言

- **WHEN** 检查 `spring-cloud-comment` 服务的 `V1.0.0__init_comment_tables.sql`
- **THEN** 其使用 PostgreSQL 语法（`TIMESTAMP`、`COMMENT ON TABLE/COLUMN`、唯一约束 `CONSTRAINT ... UNIQUE`），不含 `DATETIME`、`COMMENT '...'` 列注释与 `utf8mb4` 字符集选项

#### Scenario: comment 未启用 Flyway 执行

- **WHEN** 检查 `spring-cloud-comment` 服务 Nacos 配置（`spring-cloud-comment.yaml`）
- **THEN** `spring.flyway.enabled` 为 `false`，服务启动时 SHALL NOT 执行任何迁移脚本

### Requirement: 迁移脚本内容契约

system 服务 `V1.0.0` 迁移脚本中初始超级管理员 `admin` 的密码 SHALL 为 Argon2id 哈希（参数 memory=16384 / iterations=3 / parallelism=2），与后端 `PasswordEncoder` 一致，SHALL NOT 使用 BCrypt；`portal_content` 公开内容表 SHALL 由 article 服务的迁移脚本管理，system 服务 `V1.0.0` SHALL NOT 再包含 `portal_content` 建表。

#### Scenario: admin 初始密码为 Argon2id

- **WHEN** 检查 system 服务 `V1.0.0__init_system_tables.sql`
- **THEN** admin 用户密码为 `$argon2id$v=19$m=16384,t=3,p=2$...` 格式，且后端可用 Argon2id 校验通过（明文 `Admin@123`，与 seed.sql 种子密码约定一致）

#### Scenario: portal_content 归 article 管理

- **WHEN** 检查 system 与 article 服务的迁移脚本
- **THEN** `portal_content` 建表仅存在于 article 服务的迁移脚本中，system 服务脚本 SHALL NOT 包含该表

### Requirement: 共享库多服务使用独立 Flyway history 表

在共享同一数据库 schema 的多个服务（system/article 共享 `sca_system`）中，各服务 SHALL 通过 `spring.flyway.table` 使用独立的 schema history 表，SHALL NOT 共用默认 `flyway_schema_history` 表；`baseline-on-migrate` SHALL 与 `baseline-version: 0` 搭配，确保数据库非空（其他服务已建表）时本服务的迁移（含 V1.0.0）不被 baseline 跳过。

#### Scenario: 各服务独立 history 表

- **WHEN** 检查 `sca_system` 库
- **THEN** 存在 `flyway_schema_history_system` 与 `flyway_schema_history_article` 两张独立 history 表，system 与 article 的迁移记录互不混用，且两服务均能成功启动完成各自迁移

#### Scenario: 非空库不跳过 V1.0.0

- **WHEN** article 服务在 system 已建表的 `sca_system` 库上首次启动（其 history 表不存在）
- **THEN** Flyway baseline 到版本 0（`baseline-version: 0`），随后执行本服务 V1.0.0 与 V1.1.0 全部迁移，不因库非空而跳过