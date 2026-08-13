## MODIFIED Requirements

### Requirement: 评论表结构对齐

`blog_comment` SHALL 包含既有 comment 表一致的字段与语义：`id`（雪花主键）、`article_id`、`user_id`、`parent_id`（一级评论为 0）、`reply_to_id`、`content`、`status`（展示状态：`PENDING`/`APPROVED`/`REJECTED`/`DELETED` 字符串枚举，评论创建即置 `APPROVED` 对外可见——无审核环节，其余枚举值仅兼容历史存量数据）、`ip`、`user_agent`、`likes`、`create_time`、`update_time`、`version`、`deleted`；`blog_comment_like` SHALL 对 `(comment_id, user_id)` 建立唯一约束以保证点赞幂等。

#### Scenario: 字段与约束对齐

- **WHEN** 检查 `spring-cloud-blog` 库中 `blog_comment` 与 `blog_comment_like` 的表结构
- **THEN** 列名、类型语义与既有 comment 表一致；`blog_comment_like` 存在 `(comment_id, user_id)` 唯一约束

#### Scenario: 新建评论即对外可见

- **WHEN** 用户发表一条新评论（或回复）
- **THEN** 评论落库状态为 `APPROVED`，立即被公开评论列表查询返回，无需任何审核操作