# Tasks: 移除私信、专栏、订阅功能

## 1. 后端：删除私信（chat）代码

- [x] 1.1 删除 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/` 下 chat 类：`controller/ChatController.java`、`service/ChatService.java`、`service/impl/ChatServiceImpl.java`、`mapper/ChatConversationMapper.java`、`mapper/ChatMessageMapper.java`、`entity/ChatConversation.java`、`entity/ChatMessage.java`、`dto/ChatMessageSendDTO.java`、`vo/ChatConversationVO.java`、`vo/ChatMessageVO.java`
- [x] 1.2 删除 `config/ChatWebSocketConfig.java`、`ws/ChatWebSocketHandler.java`
- [x] 1.3 全仓 Grep 检索 `Chat`/`chat` 引用，清理 blog 服务内残留 import 与调用（保留通用 `useWebSocket` 相关，不涉及后端）

验收：`mvn clean compile -pl spring-cloud-blog -am -DskipTests` 通过，无 chat 引用

## 2. 后端：删除专栏（column）与订阅代码

- [x] 2.1 删除 `spring-cloud-blog` 下 column 类：`controller/ColumnController.java`、`service/ColumnService.java`、`service/impl/ColumnServiceImpl.java`、`mapper/ColumnMapper.java`、`mapper/ColumnSubscribeMapper.java`、`entity/Column.java`、`entity/ColumnSubscribe.java`、`dto/ColumnCreateDTO.java`、`vo/ColumnVO.java`
- [x] 2.2 检查 `ArticleServiceImpl`/`Article.java` 等文章发布/编辑逻辑中专栏关联字段，移除专栏引用
- [x] 2.3 清理 `NotificationServiceImpl` 中 `SUBSCRIBE_COLUMN` 事件生成逻辑
- [x] 2.4 全仓 Grep 检索 `Column`/`Subscribe` 引用，清理残留

验收：`mvn clean compile -pl spring-cloud-blog -am -DskipTests` 通过，无 column/subscribe 引用

## 3. 数据库脚本清理

- [x] 3.1 `script/sql/mysql/05-sca-blog-tables.sql`：移除 `blog_chat_conversation`、`blog_chat_message`、`blog_column`、`blog_column_subscribe` 表定义；调整 `blog_message` 表 `event_type`，移除 `SUBSCRIBE_COLUMN` 枚举
- [x] 3.2 `script/sql/mysql/07-sca-seed.sql`：移除专栏种子数据
- [x] 3.3 `script/sql/mysql/04-sca-system-tables.sql`：移除「专栏管理」「订阅/我的订阅」菜单项
- [x] 3.4 检查 `script/sql/postgres/`、`script/sql/mongodb/` 是否有 chat/column/subscribe 相关内容（预期无，如有则清理）

验收：脚本无四张表与相关菜单/种子定义，SQL 语法可解析

## 4. 网关清理

- [x] 4.1 `spring-cloud-alibaba/spring-cloud-gateway/src/main/resources/application.yml`：删除 chat-ws 路由（`/ws/chat`）

验收：配置无 `/ws/chat` 引用；Spring Cloud Gateway 配置加载正常

## 5. 前端：删除视图与组件

- [x] 5.1 删除 `vue-web-ui/src/views/Chats.vue`、`vue-web-ui/src/views/Subscriptions.vue`、`vue-web-ui/src/views/dashboard/Columns.vue`、`vue-web-ui/src/views/dashboard/Subscriptions.vue`
- [x] 5.2 删除 `vue-web-ui/src/components/ColumnCard.vue`
- [x] 5.3 删除 `vue-web-ui/src/composables/useChatSocket.ts`（保留通用 `useWebSocket.ts`）

验收：文件已删除，无引用残留

## 6. 前端：API、类型、路由、菜单清理

- [x] 6.1 删除 `vue-web-ui/packages/api/src/services/chat.ts`；清理 `packages/api/src/services/article.ts` 中 column 系列接口
- [x] 6.2 清理 `vue-web-ui/packages/types/src/social.ts`（Chat 类型、`SUBSCRIBE_COLUMN` 事件类型）与 `packages/types/src/blog.ts`（ColumnVO、ColumnCreateDTO）
- [x] 6.3 `vue-web-ui/src/router/index.ts`：删除私信/订阅/专栏相关路由
- [x] 6.4 `vue-web-ui/src/components/NavBar.vue`：移除私信图标与入口
- [x] 6.5 `vue-web-ui/src/views/dashboard/Follows.vue`：移除「我订阅的专栏」Tab，保留「我关注的人/关注我的人」
- [x] 6.6 `vue-web-ui/src/views/dashboard/Write.vue`：移除选专栏下拉
- [x] 6.7 `vue-web-ui/src/views/Messages.vue`：移除专栏跳转逻辑；对未知事件类型做兜底展示（不崩溃）
- [x] 6.8 清理 `vue-web-ui/src/constants/menu.ts` 与菜单 store 中订阅/专栏菜单项

验收：`pnpm typecheck` 通过；`pnpm lint` 通过

## 7. 规格同步

- [x] 7.1 删除 `openspec/specs/direct-message/`、`openspec/specs/chat-migration/` 能力域目录
- [x] 7.2 应用 `blog-domain`/`user-center`/`message-notification`/`blog-service-consolidation` 的 delta 至主 spec：（a）blog-domain 移除「专栏管理」「RSS 订阅」需求，关注关系移除订阅，更新 Purpose 去掉「RSS 订阅」；（b）user-center 移除「专栏管理」需求、「关注与订阅」改为「关注与粉丝」，更新 Purpose；（c）message-notification 移除「订阅专栏」事件，六类事件改五类，更新 Purpose；（d）blog-service-consolidation 移除私信相关需求

验收：`openspec validate --change remove-chat-column-subscription` 通过；主 spec 与 delta 一致

## 8. 验证与回归

- [x] 8.1 后端编译：`mvn clean compile -pl spring-cloud-blog -am -DskipTests`
- [x] 8.2 前端检查：`pnpm typecheck && pnpm build`（在 `vue-web-ui/` 目录执行）
- [x] 8.3 全仓 Grep 检索 `Chat`/`Column`/`Subscribe`/`SUBSCRIBE_COLUMN`，确认除归档变更外无残留
- [ ] 8.4 浏览器回归：公开浏览、文章详情（评论/点赞/收藏）、关注页、收藏页、浏览历史、消息通知、个人主页

验收：后端编译与前端构建通过，保留功能无回归