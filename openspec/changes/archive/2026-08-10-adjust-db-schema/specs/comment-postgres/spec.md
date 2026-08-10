## MODIFIED Requirements

### Requirement: 评论库自动初始化

PostgreSQL 容器首次启动 SHALL 自动执行评论建库脚本，创建独立评论库（`spring-cloud-comment`）；库内表（`blog_comment`、`blog_comment_like`、`blog_es_sync_task`）由 blog 服务启动时通过 PG 方言 Flyway 自动创建。脚本 SHALL 挂载到 PG 容器的 `docker-entrypoint-initdb.d`，容器重建卷后 SHALL 可重复初始化。

#### Scenario: 首次启动自动建库

- **WHEN** PostgreSQL 容器首次启动（或清卷后重建）
- **THEN** 自动创建 `spring-cloud-comment` 库，库内通过 blog 服务 Flyway 创建 `blog_comment`、`blog_comment_like`、`blog_es_sync_task` 三张表

#### Scenario: 初始化脚本挂载于 PG 容器

- **WHEN** 检查 compose 中 PostgreSQL 服务的 `volumes`
- **THEN** 存在指向 `script/sql/postgres/` 初始化目录的 `docker-entrypoint-initdb.d` 挂载

### Requirement: 评论表结构对齐

`blog_comment` SHALL 包含与既有 comment 表一致的字段与语义：`id`（雪花主键）、`article_id`、`user_id`、`parent_id`（一级评论为 0）、`reply_to_id`、`content`、`status`（审核状态：1=待审核 2=已审核 3=已驳回 4=已删除）、`ip`、`user_agent`、`likes`、`create_time`、`update_time`、`version`、`deleted`；`blog_comment_like` SHALL 对 `(comment_id, user_id)` 建立唯一约束以保证点赞幂等。

#### Scenario: 字段与约束对齐

- **WHEN** 检查 `spring-cloud-comment` 库中 `blog_comment` 与 `blog_comment_like` 的表结构
- **THEN** 列名、类型语义与既有 comment 表一致；`blog_comment_like` 存在 `(comment_id, user_id)` 唯一约束

### Requirement: PostgreSQL 方言

评论建表脚本 SHALL 使用 PostgreSQL 方言编写（`TIMESTAMP`、`BIGINT`、`CHECK` 约束、`VARCHAR(n)`），SHALL 不包含 MySQL 私有语法（`AUTO_INCREMENT`、`COMMENT` 列注释、`ENGINE=InnoDB` 等），SHALL 在纯净 PostgreSQL 实例上执行成功。

#### Scenario: 脚本在 PostgreSQL 执行成功

- **WHEN** 在 PostgreSQL 中执行评论建表脚本
- **THEN** 无语法错误，三张表创建成功，未使用 MySQL 私有语法