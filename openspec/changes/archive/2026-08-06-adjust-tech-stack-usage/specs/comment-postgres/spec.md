## Purpose

定义评论数据落位 PostgreSQL 的建表契约，使评论表以 PG 方言在独立评论库中初始化且结构与 comment 服务现有 MySQL 版本对齐，为后续后端数据源切换提供就绪的基础设施。

## ADDED Requirements

### Requirement: 评论库自动初始化

PostgreSQL 容器首次启动 SHALL 自动执行评论初始化脚本，创建独立评论库（`sca_comment`）及 `t_comment`、`t_comment_like` 两张表；脚本 SHALL 挂载到 PG 容器的 `docker-entrypoint-initdb.d`，容器重建卷后 SHALL 可重复初始化。

#### Scenario: 首次启动自动建库建表

- **WHEN** PostgreSQL 容器首次启动（或清卷后重建）
- **THEN** 自动创建 `sca_comment` 库，其中存在 `t_comment` 与 `t_comment_like` 两张表

#### Scenario: 初始化脚本挂载于 PG 容器

- **WHEN** 检查 compose 中 PostgreSQL 服务的 `volumes`
- **THEN** 存在指向 `script/sql/init/` 下 postgres 初始化目录的 `docker-entrypoint-initdb.d` 挂载

### Requirement: 评论表结构对齐

`t_comment` SHALL 包含与 comment 服务 MySQL 版 V1.0.0 一致的字段与语义：`id`（雪花主键）、`article_id`、`user_id`、`parent_id`（一级评论为 0）、`reply_to_id`、`content`、`status`（审核状态）、`ip`、`user_agent`、`likes`、`create_time`、`update_time`、`version`、`deleted`；`t_comment_like` SHALL 对 `(comment_id, user_id)` 建立唯一约束以保证点赞幂等。

#### Scenario: 字段与约束对齐

- **WHEN** 检查 `sca_comment` 库中 `t_comment` 与 `t_comment_like` 的表结构
- **THEN** 列名、类型语义与 comment 服务 MySQL 版 V1.0.0 一致；`t_comment_like` 存在 `(comment_id, user_id)` 唯一约束

### Requirement: PostgreSQL 方言

评论初始化脚本 SHALL 使用 PostgreSQL 方言编写（`TIMESTAMP`、`BIGINT`、`CHECK` 约束、`VARCHAR(n)`），SHALL 不包含 MySQL 私有语法（`AUTO_INCREMENT`、`COMMENT` 列注释、`ENGINE=InnoDB` 等），SHALL 在纯净 PostgreSQL 实例上执行成功。

#### Scenario: 脚本在 PostgreSQL 执行成功

- **WHEN** 在 PostgreSQL 中执行评论初始化脚本
- **THEN** 无语法错误，两张表创建成功，未使用 MySQL 私有语法