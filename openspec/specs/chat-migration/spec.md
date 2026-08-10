## Purpose

定义私信（chat）模块从 `spring-cloud-system` 迁移至 `spring-cloud-blog` 后的契约：模块归属、接口路径、WebSocket 端点、数据存储与前端消费方对齐，保证迁移后私信行为（发送/会话/游标增量/未读清零）与迁移前一致。

## Requirements

### Requirement: 私信模块归属

系统 SHALL 将 `spring-cloud-system` 的私信模块（`com.xytang.system.chat` 包、`ChatController`、`ChatService`、`ChatConversation`/`ChatMessage` 实体、`Chat*Mapper`）迁移至 `spring-cloud-blog` 的 `com.xytang.blog` 顶级包，按技术分层（controller/service/mapper/entity/dto/vo/config/ws）承载 chat 相关类，不再保留 `com.xytang.blog.chat` 子包；私信数据表 `t_chat_conversation`、`t_chat_message` SHALL 保持不变，仍存于 MySQL `sca_system` 库。

#### Scenario: 迁移后私信模块归属 blog

- **WHEN** 检查 blog 服务源码目录
- **THEN** 存在 `com.xytang.blog` 顶级包下的 chat 相关类（controller 层 `ChatController`、service 层 `ChatService`/`ChatServiceImpl`、entity 层 `ChatConversation`/`ChatMessage`、mapper 层 `ChatConversationMapper`/`ChatMessageMapper`、ws 层 `ChatWebSocketHandler`），不存在 `com.xytang.blog.chat` 子包，system 服务中不存在 chat 相关代码

#### Scenario: 私信数据表不变

- **WHEN** 检查 MySQL `sca_system` 库
- **THEN** `t_chat_conversation`、`t_chat_message` 表结构完整，历史私信数据可正常查询

### Requirement: 私信接口路径

系统 SHALL 将私信接口路径由 `/api/system/chats/**` 变更为 `/api/blog/chats/**`，网关 SHALL 新增 `/api/blog/**` 路由转发至 `spring-cloud-blog`；私信接口行为（发送、会话列表、会话内消息分页/游标增量、未读清零）SHALL 与迁移前一致。

#### Scenario: 私信接口新路径可用

- **WHEN** 前端请求 `POST /api/blog/chats/messages`、`GET /api/blog/chats/conversations`、`GET /api/blog/chats/conversations/{id}/messages?afterId=...`、`PATCH /api/blog/chats/conversations/{id}/read`
- **THEN** 网关转发至 blog 服务，返回 `R<T>` 结构与迁移前一致的响应

#### Scenario: 旧路径不再路由

- **WHEN** 请求迁移前的 `/api/system/chats/**`
- **THEN** 网关不将该前缀路由至 blog（system 无对应接口），不存在私信能力残留

### Requirement: 私信 WebSocket 端点

私信 WebSocket 端点 `/ws/chat` SHALL 由 blog 服务承载（`ChatWebSocketHandler` 迁移），前端仍经网关 `ws://localhost:8080/ws/chat?token=xxx` 连接，鉴权与消息推送行为与迁移前一致。

#### Scenario: 私信 WebSocket 实时推送

- **WHEN** 用户 A 与用户 B 均建立 `/ws/chat` 连接，A 发送私信
- **THEN** B 实时收到推送；B 断线期间的消息在重连后经游标 `afterId` 增量拉取补齐

#### Scenario: 网关转发目标为 blog

- **WHEN** 查看网关 `/ws/**` 路由
- **THEN** `/ws/chat` 的转发目标为 `lb:ws://spring-cloud-blog`

### Requirement: 前端消费方对齐

系统 SHALL 将前端私信消费方路径由 `/api/system/chats/**` 更新为 `/api/blog/chats/**`，包括 `vue-web-ui/packages/api/src/services/chat.ts`、`vue-web-ui/src/views/Chats.vue` 及其菜单/路由引用；前端私信页面行为（会话列表、消息收发、未读角标）SHALL 与迁移前一致。

#### Scenario: 前端私信 API 路径更新

- **WHEN** 检索前端源码中的 `/api/system/chats` 引用
- **THEN** 全部更新为 `/api/blog/chats`，无残留旧路径

#### Scenario: 私信页面功能可用

- **WHEN** 登录用户在浏览器打开私信页并发送一条消息给另一用户
- **THEN** 会话列表、消息列表、未读清零功能正常，另一用户实时或重连后收到