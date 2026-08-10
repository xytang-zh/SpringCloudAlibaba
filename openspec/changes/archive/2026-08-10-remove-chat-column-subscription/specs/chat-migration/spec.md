## REMOVED Requirements

<!-- 私信迁移能力域整体移除：私信能力已删除，迁移契约不再需要 -->

### Requirement: 私信模块归属

**Reason**: 私信能力整体移除后，私信模块从 system 迁移至 blog 的归属契约不再有意义。

**Migration**: 删除 blog 服务下全部 chat 相关代码，无需保留私信模块归属约定。

### Requirement: 私信接口路径

**Reason**: `/api/blog/chats/**` 私信接口路径随私信功能一并移除。

**Migration**: 删除 `ChatController` 全部接口，前端删除 `chat.ts` 中 `/api/blog/chats` 引用。

### Requirement: 私信 WebSocket 端点

**Reason**: `/ws/chat` WebSocket 端点随私信功能一并移除。

**Migration**: 删除 `ChatWebSocketConfig`、`ChatWebSocketHandler` 与网关 chat-ws 路由。

### Requirement: 前端消费方对齐

**Reason**: 前端私信消费方（`Chats.vue`、`chat.ts`、`NavBar.vue` 私信入口、路由表）随私信功能一并移除。

**Migration**: 删除 `vue-web-ui/src/views/Chats.vue`、`vue-web-ui/src/composables/useChatSocket.ts`、`vue-web-ui/packages/api/src/services/chat.ts`，清理 `NavBar.vue` 与路由表中私信引用。