## 1. 迁移脚本调整

- [x] 1.1 拆分 system 迁移 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/resources/db/migration/V1.4.0__add_message_and_chat_tables.sql`：仅保留 `t_message` 建表段与新表头注释，移除 `t_chat_conversation` / `t_chat_message` 两段
- [x] 1.2 新增 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/resources/db/migration/mysql/V1.3.0__create_chat_tables.sql`：创建 `t_chat_conversation`（含 `UNIQUE(user_a,user_b)`、`idx_user_a_time`、`idx_user_b_time`）与 `t_chat_message`（含 `idx_conversation_time`、`idx_conversation_id_id`），全部字段沿用旧 DDL 并写三段式行尾注释

## 2. 索引与查询路径核对

- [x] 2.1 用 Grep 核对 `com.xytang.blog.chat.mapper.ChatMessageMapper` / `ChatConversationMapper` / `resources/mapper` 下无自定义 SQL 需随索引变更同步（若存在 XML 则就地更新）
- [x] 2.2 核对 `ChatServiceImpl` 三处查询与索引匹配：`pageMessages`(created_time DESC)、`pullIncrement`(id ASC)、`listConversations`(user_a/user_b OR + last_message_time)

## 3. 并发建会话竞态处理

- [x] 3.1 修改 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/chat/service/impl/ChatServiceImpl.java` 的 `findOrCreateConversation`：`insert` 处精确捕获 `DuplicateKeyException`（`org.springframework.dao`），冲突后重查返回既有会话，不向外抛
- [x] 3.2 为竞态处理补充 Javadoc/行尾注释：说明 InnoDB 唯一键冲突阻塞语义（撞键即对方已提交）、`DuplicateKeyException` 仅来自会话唯一键、捕获不抛出则事务正常提交

## 4. 验证

- [x] 4.1 编译验证：`mvn -pl spring-cloud-services/spring-cloud-blog -am clean install -DskipTests` BUILD SUCCESS + checkstyle 0 违规（服务停止后完整跑通）
- [x] 4.2 全新数据库索引验证：迁移执行后 `SHOW INDEX FROM t_chat_message;` 与 `SHOW INDEX FROM t_chat_conversation;` 核对 5 个索引齐全、无旧表残留（已在临时空库 sca_verify_chat 执行 V1.3.0 验证 5 个非主键索引齐全后清理）
- [x] 4.3 并发场景验证：playwright 双账号（alice01/bobuser，互关且无既有会话）经 Vite 代理并发发送首条私信，双方均 code=200，库中 `t_chat_conversation` 仅 1 条、`t_chat_message` 2 条；修复过程中发现并解决了 RR 快照读导致撞键重查返回 null 的 NPE（改用 FOR UPDATE 当前读）
- [x] 4.4 已初始化环境迁移说明：确认 design.md 的 Migration Plan（重建或手动 DROP + flyway repair）已同步到受影响服务的 CLAUDE.md 或迁移脚本头注释