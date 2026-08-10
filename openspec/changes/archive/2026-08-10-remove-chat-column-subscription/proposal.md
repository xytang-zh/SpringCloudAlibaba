# Proposal: 移除私信、专栏、订阅功能

## Why

本项目是学习型项目，追求功能简单清晰。当前社交功能过于庞杂：私信（WebSocket 实时聊天 + 关注校验 + 条数限制）、专栏、专栏订阅、RSS 订阅等大量能力与核心学习目标（博客文章的发布/浏览/评论/收藏）无直接关联，维护成本高。决定移除私信、专栏、订阅（含 RSS）三类能力，仅保留关注、用户主页、收藏、浏览历史、评论等简单社交功能。

## What Changes

**移除私信（chat/direct-message）** — **BREAKING**
- 后端：删除 blog 服务 `com.xytang.blog` 下全部 chat 相关类（`ChatController`/`ChatService`/`ChatServiceImpl`/`ChatConversation`/`ChatMessage`/`ChatMessageSendDTO`/`ChatConversationVO`/`ChatMessageVO`/`ChatConversationMapper`/`ChatMessageMapper`/`ChatWebSocketConfig`/`ChatWebSocketHandler`）
- 网关：删除 `/ws/chat` WebSocket 路由
- 数据库：从 `05-sca-blog-tables.sql` 移除 `blog_chat_conversation`、`blog_chat_message` 表定义
- 前端：删除 `Chats.vue`、`useChatSocket.ts`、`chat.ts`、`social.ts` 中 Chat 类型、`NavBar.vue` 私信图标与入口、路由表中私信路由
- 规格：整体移除 `direct-message`、`chat-migration` 两个能力域

**移除专栏（column）** — **BREAKING**
- 后端：删除 `ColumnController`/`ColumnService`/`ColumnServiceImpl`/`Column`/`ColumnSubscribe`/`ColumnCreateDTO`/`ColumnVO`/`ColumnMapper`/`ColumnSubscribeMapper`
- 数据库：从 `05-sca-blog-tables.sql` 移除 `blog_column`、`blog_column_subscribe` 表定义；从 `07-sca-seed.sql` 移除专栏种子数据；从 `04-sca-system-tables.sql` 移除「专栏管理」「订阅/我的订阅」菜单项
- 前端：删除 `dashboard/Columns.vue`、`ColumnCard.vue`、`Subscriptions.vue`、`dashboard/Subscriptions.vue`；`dashboard/Follows.vue` 移除「我订阅的专栏」Tab；`dashboard/Write.vue` 移除选专栏下拉；`article.ts` 移除 column 系列接口；`blog.ts` 移除 ColumnVO；`Messages.vue` 移除专栏跳转

**移除订阅（subscription，专栏订阅）** — **BREAKING**
- 专栏订阅逻辑随专栏一并删除（`toggleColumnSubscribe`、`ColumnSubscribeMapper`/`ColumnSubscribe`）
- 站内通知事件 `SUBSCRIBE_COLUMN` 随订阅删除：`05-sca-blog-tables.sql` 中 `blog_message` 约束、`social.ts` 事件类型、`message-notification` 规格「订阅我的专栏」需求
- RSS 订阅（规格层需求，代码未实现）：从 `blog-domain` 移除「RSS 订阅」需求

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `direct-message`: 能力域整体移除（私信会话/消息/关注校验/WebSocket 推送全部删除）
- `chat-migration`: 能力域整体移除（私信迁入 blog 服务契约不再需要）
- `blog-domain`: 移除「专栏管理」「RSS 订阅」需求；「互动」与「关注关系」需求移除订阅相关场景，保留点赞/收藏/关注
- `user-center`: 移除「专栏管理」需求；「关注与订阅」需求移除订阅部分，仅保留关注
- `message-notification`: 移除「订阅我的专栏」事件类型及对应场景
- `blog-service-consolidation`: 移除私信模块归属、`/ws/chat` WebSocket 端点、私信相关网关路由需求

## Impact

- **后端**：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog`（controller/service/mapper/entity/dto/vo/config/ws 层删除 chat/column 类）、`spring-cloud-alibaba/spring-cloud-gateway/src/main/resources/application.yml`（删除 chat-ws 路由）
- **数据库脚本**：`script/sql/mysql/04-sca-system-tables.sql`（菜单）、`05-sca-blog-tables.sql`（表）、`07-sca-seed.sql`（种子）
- **前端**：`vue-web-ui/src/views/`（Chats.vue、Subscriptions.vue、dashboard/Columns.vue、dashboard/Subscriptions.vue、dashboard/Follows.vue、dashboard/Write.vue、Messages.vue）、`vue-web-ui/src/components/`（ColumnCard.vue、NavBar.vue）、`vue-web-ui/src/composables/useChatSocket.ts`、`vue-web-ui/src/router/index.ts`、`vue-web-ui/packages/api/src/services/`（chat.ts、article.ts）、`vue-web-ui/packages/types/src/`（social.ts、blog.ts）
- **规格**：`openspec/specs/`（删除 direct-message、chat-migration；修改 blog-domain、user-center、message-notification、blog-service-consolidation）

## Non-goals

- 保留关注（Follow）、用户主页（author-profile）、收藏（Favorite）、浏览历史（browse-history）、评论（Comment）能力，本次不做任何改动
- 不重写上述保留功能的实现
- 不处理已运行数据库实例中的存量私人数据（私信/专栏数据仅从初始化脚本移除定义，存量数据由用户自行决定清理）
- 不涉及消息通知中评论/回复/点赞/收藏/关注事件（保留）