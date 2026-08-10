## Purpose

定义「数据库初始化与建表全部由 Docker 编排执行」的契约：建库、建表、种子数据均在容器首次启动时由 docker-entrypoint-initdb.d 脚本完成，各服务停用 Flyway 迁移，实现基础设施脚本单一来源管理。

## ADDED Requirements

### Requirement: 初始化全由 Docker 编排

MySQL / PostgreSQL / MongoDB 容器首次启动 SHALL 自动执行全部初始化：建库、建表、索引、种子数据；初始化脚本 SHALL 挂载到各容器 `docker-entrypoint-initdb.d`，容器清卷重建后 SHALL 可重复初始化。业务建表脚本 SHALL 从各服务迁移目录移入 `script/sql/{mysql,postgres}/`，由 docker 统一管理。

#### Scenario: MySQL 初始化完整

- **WHEN** MySQL 容器首次启动（或清卷后重建）
- **THEN** 自动创建 `spring-cloud-system` 与 `spring-cloud-blog` 两库，库内 system_* 与 blog_* 业务表全部创建完成，种子数据自动写入

#### Scenario: PostgreSQL 初始化完整

- **WHEN** PostgreSQL 容器首次启动（或清卷后重建）
- **THEN** 自动创建 `spring-cloud-blog` 库，库内 blog_comment / blog_comment_like / blog_es_sync_task 表创建完成

#### Scenario: MongoDB 初始化完整

- **WHEN** MongoDB 容器首次启动（或清卷后重建）
- **THEN** 自动创建 `spring-cloud-common` 与 `spring-cloud-blog` 两库及各自集合（common_operation_log / common_behavior_trace / blog_article_draft / blog_article_browse_history）

### Requirement: 服务停用 Flyway

各业务服务 SHALL 停用 Flyway 迁移：`spring-cloud-system` 关闭 `flyway.enabled` 并移除迁移目录与依赖；`spring-cloud-blog` 移除 `BlogFlywayConfig` 双 Flyway Bean 及迁移目录；服务启动 SHALL 不再执行任何建表/迁移脚本，仅读取 docker 已建好的表。

#### Scenario: 服务启动不再建表

- **WHEN** 检查 system / blog 服务启动日志
- **THEN** 无 Flyway 迁移日志，服务直接连接 docker 已建好的表并正常启动

#### Scenario: 迁移脚本目录移除

- **WHEN** 检查 `spring-cloud-system/src/main/resources/db/migration` 与 `spring-cloud-blog/src/main/resources/db/migration` 及 flyway 依赖
- **THEN** 迁移目录与 Flyway 相关配置/Bean 均不存在