## ADDED Requirements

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