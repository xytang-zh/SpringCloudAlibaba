## REMOVED Requirements

<!-- 私信能力域整体移除：会话/消息/关注校验/WebSocket 推送/未读计数等全部删除 -->

### Requirement: 会话与消息发送

**Reason**: 学习项目追求功能精简，私信（站内聊天）能力与核心学习目标（博客文章发布/浏览/评论/收藏）无直接关联，整体移除以降低维护成本。

**Migration**: 删除 blog 服务 `com.xytang.blog` 下全部 chat 相关类（`ChatController`/`ChatService`/`ChatServiceImpl`/`ChatConversation`/`ChatMessage`/`ChatMessageSendDTO`/`ChatConversationVO`/`ChatMessageVO`/`ChatConversationMapper`/`ChatMessageMapper`），删除 `blog_chat_conversation`、`blog_chat_message` 表定义。

### Requirement: 关注与条数限制

**Reason**: 私信发送的关系统校验与条数限制（未互关限 1 条）随私信功能一并移除。

**Migration**: 无，私信发送逻辑整体删除。

### Requirement: 会话列表

**Reason**: 会话列表查询随私信功能一并移除。

**Migration**: 删除 `ChatController` 会话列表接口，前端删除 `Chats.vue` 与 `chat.ts`、`useChatSocket.ts`。

### Requirement: 会话内消息拉取

**Reason**: 会话内消息分页/游标增量拉取随私信功能一并移除。

**Migration**: 无，私信消息查询逻辑整体删除。

### Requirement: WebSocket 实时推送

**Reason**: 私信 WebSocket 实时推送随私信功能一并移除，网关 `/ws/chat` 路由一并删除。

**Migration**: 删除 `ChatWebSocketConfig`、`ChatWebSocketHandler`，删除网关 `application.yml` 中 chat-ws 路由与前端 `NavBar.vue` 私信入口。

### Requirement: 在线状态与未读计数

**Reason**: 在线状态维护与私信未读计数随私信功能一并移除。

**Migration**: 无，未读计数逻辑整体删除。

### Requirement: 权限隔离

**Reason**: 私信数据权限隔离约束随私信功能一并移除。

**Migration**: 无。

### Requirement: 并发首次会话唯一性

**Reason**: 并发建会话唯一性约束随私信功能一并移除。

**Migration**: 无，`blog_chat_conversation` 表及唯一约束随表定义一并删除。