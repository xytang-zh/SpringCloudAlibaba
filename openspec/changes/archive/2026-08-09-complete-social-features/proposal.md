## Why

当前项目存在三个"前端占位、后端未实现"的功能盲区：`Messages.vue`（消息通知）与 `Chats.vue`（私信）均为空态占位，后端无任何消息/私信模块；`BrowseHistory.vue`（浏览历史）同样是占位页，后端无接口与存储。用户发出评论/点赞/关注等行为后，对方无法收到任何通知，平台缺少基础的社交闭环。同时修改密码接口功能完整但缺少敏感操作日志与前端强度校验。

## What Changes

- **新增站内消息通知**：点赞、评论、回复、收藏、订阅专栏、关注 6 类事件触发站内信，写入 `spring-cloud-system` 新增的消息表（MySQL）；导航栏/消息页展示未读红点（未读数存 Redis 实时更新）；消息列表支持单条标记已读与一键全部已读；`Messages.vue` 由占位改为真实消息列表。
- **新增私信功能**：会话 + 私信消息表（MySQL）存于 `spring-cloud-system`；WebSocket 实时推送（网关转发 + 前端 `useWebSocket` 封装重连与心跳）为主通道，游标增量拉取为断连兜底；Redis 管理在线状态与会话未读数；私信支持文本 + 图片（MinIO 对象存储上传）。
- **私信关注限制**：发信方必须先关注接收方；未互关时发信方累计仅可发送 1 条（严格防刷，取关重关不重置额度）；互关后解除条数限制自由互发；规则对称（B 回信同样需先关注 A）。
- **新增浏览历史**：文章详情页浏览行为记录到 MongoDB（`spring-cloud-article`），同日去重、保留最近 90 天、时间倒序分页；`BrowseHistory.vue` 由占位改为真实列表。
- **密码修改增强**：`AuthController.updatePassword` 增加敏感操作日志；前端 `Password.vue` 补充密码强度校验与两次输入一致的二次校验（后端 DTO 校验兜底不变）。

## Capabilities

### New Capabilities

- `message-notification`: 站内消息通知——6 类社交事件生成站内信、未读红点计数（Redis）、单条/全部已读
- `direct-message`: 私信——会话与消息存储、WebSocket 实时推送 + 增量拉取兜底、关注限制与条数限制、文本+图片
- `browse-history`: 浏览历史——文章浏览行为记录（MongoDB）、同日去重、90 天保留、倒序分页

### Modified Capabilities

<!-- 无：user-auth 已有"修改密码"需求，本次仅实现层面增强，不改变行为要求；dashboard 的菜单入口（消息/私信/浏览历史）路由已存在，行为不变 -->

## Impact

- **受影响模块（后端）**
  - `spring-cloud-system`：新增 `NotificationController/Service/Mapper`、`t_message` 表及 Flyway 迁移；新增 `ChatController/Service`、`t_chat_conversation`/`t_chat_message` 表；新增 WebSocket 端点（`/ws/chat`）与 Redis 在线/未读管理；网关路由新增 `/api/system/messages/**`、`/api/system/chats/**`
  - `spring-cloud-auth`：`AuthController.updatePassword` 增加 `@OperationLog` 注解
  - `spring-cloud-article`：新增浏览历史记录接口与查询接口、MongoDB 集合 `article_browse_history`
  - `spring-cloud-comment`：评论/回复事件触发点在 `CommentServiceImpl` 增加通知调用
  - 网关 `spring-cloud-gateway`：WebSocket 路由（`/ws/**`）转发到 `spring-cloud-system`
- **受影响模块（前端 `vue-web-ui`）**
  - `packages/api`：新增 `message`、`chat`、`browseHistory` 服务模块
  - `src/views/Messages.vue`、`src/views/Chats.vue`、`src/views/dashboard/BrowseHistory.vue` 由占位改为真实页面
  - `src/views/dashboard/Password.vue` 增加密码强度/一致性校验
  - `src/components/NavBar.vue` 增加消息未读红点
  - 新增 `src/composables/useWebSocket.ts`（重连 + 心跳）
- **数据结构**：MySQL 新增 `sca_system` 库 3 张表（消息、会话、私信消息）；MongoDB 新增 `article_browse_history` 集合；Redis 新增未读计数与用户在线状态 key
- **依赖/组件**：复用现有 MinIO（图片上传）、Redisson（Redis 客户端）、Sa-Token（鉴权）、Nacos（配置）；引入 Spring WebSocket / `spring-boot-starter-websocket`（父 POM 统一声明版本）

## Non-goals

- 私信不并入站内消息通知体系，两者独立（用户明确要求"私信和消息通知不应混为一谈"）
- 不做基于邮件/短信/第三方 IM（微信/企微）的外部通知触达
- 不做群聊、视频/语音消息、消息已读回执的全局状态同步（仅会话内未读数）
- 不新增独立后端服务，全部并入现有服务（`system`/`article`/`auth`/`comment`），遵循"后端简化整合"方向
- 不做评论/点赞等事件的实时 WebSocket 推送（通知仅站内信 + 红点，进入页面拉取）