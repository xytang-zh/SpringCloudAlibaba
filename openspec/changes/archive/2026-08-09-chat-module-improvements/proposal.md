## Why

私信模块存在 3 处工程问题：① `t_chat_message` 索引 `(conversation_id, created_time)` 与游标增量查询 `WHERE conversation_id=? AND id>afterId ORDER BY id` 不匹配，增量拉取走不上索引；② `t_chat_conversation` 会话列表查询 `WHERE user_a=? OR user_b=? ORDER BY last_message_time DESC` 无法命中 `UNIQUE(user_a, user_b)` 联合索引，退化为全表扫描；③ `findOrCreateConversation` 在双方并发发送首条消息时同时 insert，撞唯一键抛异常导致发送失败。此外私信代码已迁入 blog 服务，但 `t_chat_*` 建表脚本仍滞留 system 的 V1.4.0 迁移中，表归属与实际代码归属不一致。

## What Changes

- 调整 `t_chat_message` 索引：新增 `(conversation_id, id)` 支撑游标增量查询，保留 `(conversation_id, created_time)` 支撑历史分页倒序。
- 为 `t_chat_conversation` 新增 `(user_a, last_message_time)`、`(user_b, last_message_time)` 两个单列索引，支撑会话列表 `OR` 查询（MySQL index_merge）。
- `ChatServiceImpl.findOrCreateConversation` 处理并发建会话竞态：唯一键冲突时捕获后重查返回既有会话，保证同一对用户并发首条消息双方均发送成功、且仅产生一条会话。
- 迁移脚本挪位：将 `t_chat_conversation` / `t_chat_message` 建表脚本从 `system/V1.4.0` 迁移至 blog mysql 迁移目录（新增 `V1.3.0__create_chat_tables.sql`），`system/V1.4.0` 仅保留 `t_message` 站内通知；已初始化环境需按设计说明重建或手动处理后使 blog 迁移重建表。

## Capabilities

### New Capabilities

（无新增能力）

### Modified Capabilities

- `direct-message`: 新增并发场景保证——同一对用户并发首次发送时仅产生一条会话，且双方发送均成功（现状下会撞唯一键抛异常）。

## Impact

- 涉及的后端模块：
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/resources/db/migration/V1.4.0__add_message_and_chat_tables.sql`（拆分，仅保留 `t_message`）
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/resources/db/migration/mysql/`（新增 `V1.3.0__create_chat_tables.sql`）
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/chat/service/impl/ChatServiceImpl.java`（竞态处理）
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/chat/mapper/ChatMessageMapper.java` / `ChatConversationMapper.java`（如涉及索引相关 XML 同步）
- 涉及的数据库：MySQL `sca_system`（`t_chat_conversation`、`t_chat_message`、`t_message`）
- 前端无影响。

## Non-goals

- 不实现消息撤回/删除、会话删除、消息级已读（`read_at`）等新能力。
- 不做私信大表分库分表（ShardingSphere）。
- 不调整关注校验与条数限制规则。
- 不为已初始化环境提供平滑在线迁移（个人学习项目，环境可重建，按设计说明处理）。