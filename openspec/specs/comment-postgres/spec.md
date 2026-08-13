## Purpose

定义评论数据落位 PostgreSQL 的建表契约，使评论表以 PG 方言在独立评论库中初始化且结构与 comment 服务现有 MySQL 版本对齐，为后续后端数据源切换提供就绪的基础设施。

## Requirements

### Requirement: 评论库自动初始化

PostgreSQL 容器首次启动 SHALL 自动执行评论建库建表脚本，创建服务名同名的独立评论库（`spring-cloud-blog`）；库内表（`blog_comment`、`blog_comment_like`、`blog_es_sync_task`）SHALL 由 docker-initdb 脚本直接创建（不再由 blog 服务 Flyway 创建）。脚本 SHALL 挂载到 PG 容器的 `docker-entrypoint-initdb.d`，容器重建卷后 SHALL 可重复初始化。

#### Scenario: 首次启动自动建库建表

- **WHEN** PostgreSQL 容器首次启动（或清卷后重建）
- **THEN** 自动创建 `spring-cloud-blog` 库，库内存在 `blog_comment`、`blog_comment_like`、`blog_es_sync_task` 三张表，旧库名 `spring-cloud-comment` 不存在

#### Scenario: 初始化脚本挂载于 PG 容器

- **WHEN** 检查 compose 中 PostgreSQL 服务的 `volumes`
- **THEN** 存在指向 `script/sql/postgres/` 初始化目录的 `docker-entrypoint-initdb.d` 挂载

### Requirement: 评论表结构对齐

`blog_comment` SHALL 包含既有 comment 表一致的字段与语义：`id`（雪花主键）、`article_id`、`user_id`、`parent_id`（一级评论为 0）、`reply_to_id`、`content`、`status`（展示状态：`PENDING`/`APPROVED`/`REJECTED`/`DELETED` 字符串枚举，评论创建即置 `APPROVED` 对外可见——无审核环节，其余枚举值仅兼容历史存量数据）、`ip`、`user_agent`、`likes`、`create_time`、`update_time`、`version`、`deleted`；`blog_comment_like` SHALL 对 `(comment_id, user_id)` 建立唯一约束以保证点赞幂等。

#### Scenario: 字段与约束对齐

- **WHEN** 检查 `spring-cloud-blog` 库中 `blog_comment` 与 `blog_comment_like` 的表结构
- **THEN** 列名、类型语义与既有 comment 表一致；`blog_comment_like` 存在 `(comment_id, user_id)` 唯一约束

#### Scenario: 新建评论即对外可见

- **WHEN** 用户发表一条新评论（或回复）
- **THEN** 评论落库状态为 `APPROVED`，立即被公开评论列表查询返回，无需任何审核操作

### Requirement: PostgreSQL 方言

评论建表脚本 SHALL 使用 PostgreSQL 方言编写（`TIMESTAMP`、`BIGINT`、`CHECK` 约束、`VARCHAR(n)`），SHALL 不包含 MySQL 私有语法（`AUTO_INCREMENT`、`COMMENT` 列注释、`ENGINE=InnoDB` 等），SHALL 在纯净 PostgreSQL 实例上执行成功。

#### Scenario: 脚本在 PostgreSQL 执行成功

- **WHEN** 在 PostgreSQL 中执行评论建表脚本
- **THEN** 无语法错误，三张表创建成功，未使用 MySQL 私有语法

### Requirement: 评论删除可审计

系统 SHALL 在删除评论（本人或管理员，含级联删除二级回复）时记录审计信息，使删除操作可追溯：审计内容 SHALL 包含操作人用户 ID、被删除的目标评论 ID、级联删除的评论数量、所属文章 ID、删除时间；审计记录 SHALL 写入统一操作日志集合（MongoDB `common_operation_log`），与既有操作日志链路一致。

#### Scenario: 删除一级评论记录审计

- **WHEN** 管理员或评论本人删除一条一级评论（其下存在多条回复）
- **THEN** 操作日志集合新增一条记录，包含操作人 ID、目标评论 ID、级联删除的评论总数（含回复）、文章 ID 与删除时间

#### Scenario: 删除单条回复记录审计

- **WHEN** 用户删除一条二级回复
- **THEN** 操作日志集合新增一条记录，级联数量为 1

### Requirement: 对外可见评论可得性基线

系统 SHALL 保证文章对外评论列表（`/articles/{articleId}/comments`）返回所有 `status=APPROVED` 且未逻辑删除（`deleted=0`）的评论；任何使评论不可见的操作（删除）SHALL 经过审计日志记录，禁止产生"无记录的全量不可见"状态。

#### Scenario: 列表只返回可见评论

- **WHEN** 游客或登录用户查询文章评论列表
- **THEN** 返回记录均为 `APPROVED` 且 `deleted=0` 的评论，数量与数据库该状态计数一致

#### Scenario: 评论数计数与可见评论一致

- **WHEN** 文章详情展示评论数
- **THEN** 展示的评论数等于该文章对外可见评论的实际数量（Redis 计数与 PG 可见评论数最终一致，删除/新建后同步更新）