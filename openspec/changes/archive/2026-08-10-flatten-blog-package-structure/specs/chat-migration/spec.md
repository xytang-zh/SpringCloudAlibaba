## MODIFIED Requirements

### Requirement: 私信模块归属

系统 SHALL 将 `spring-cloud-system` 的私信模块（`com.xytang.system.chat` 包、`ChatController`、`ChatService`、`ChatConversation`/`ChatMessage` 实体、`Chat*Mapper`）迁移至 `spring-cloud-blog` 的 `com.xytang.blog` 顶级包，按技术分层（controller/service/mapper/entity/dto/vo/config/ws）承载 chat 相关类，不再保留 `com.xytang.blog.chat` 子包；私信数据表 `t_chat_conversation`、`t_chat_message` SHALL 保持不变，仍存于 MySQL `sca_system` 库。

#### Scenario: 迁移后私信模块归属 blog

- **WHEN** 检查 blog 服务源码目录
- **THEN** 存在 `com.xytang.blog` 顶级包下的 chat 相关类（controller 层 `ChatController`、service 层 `ChatService`/`ChatServiceImpl`、entity 层 `ChatConversation`/`ChatMessage`、mapper 层 `ChatConversationMapper`/`ChatMessageMapper`、ws 层 `ChatWebSocketHandler`），不存在 `com.xytang.blog.chat` 子包，system 服务中不存在 chat 相关代码

#### Scenario: 私信数据表不变

- **WHEN** 检查 MySQL `sca_system` 库
- **THEN** `t_chat_conversation`、`t_chat_message` 表结构完整，历史私信数据可正常查询