## 1. 数据库与基础设施准备

- [x] 1.1 `spring-cloud-system/src/main/resources/db/migration/` 新增 Flyway 迁移 `V1.4.0__add_message_and_chat_tables.sql`（实际已存在 V1.3.0，故用 V1.4.0）：创建 `t_message`（receiver_id/sender_id/event_type/target_type/target_id/target_title/is_read/created_time，复合索引 receiver_id+is_read+created_time）、`t_chat_conversation`（UNIQUE(user_a,user_b)、unread_a/unread_b）、`t_chat_message`（conversation_id+created_time 索引）
- [x] 1.2 `script/mongodb/` 的 `01-init-collections.js` 补充 `article_browse_history` 集合 + 唯一索引 `(userId, articleId, browseDate)` 与 `(userId, browseTime)` 索引
- [x] 1.3 网关 `spring-cloud-gateway/src/main/resources/application.yml` 新增路由 `chat-ws`：`Path=/ws/chat/**` → `uri: lb:ws://spring-cloud-system`，`filters: [TraceId]`（参照现有 `monitor-ws` 配置）
- [x] 1.4 `spring-boot-starter-websocket` 依赖已存在于 `spring-cloud-system` POM（版本由 Spring Boot BOM 管理），无需改动
- [x] 1.5 验收：`mvn clean install` 编译通过；服务启动后 Flyway 自动建表，`SHOW TABLES` 确认 `t_message`/`t_chat_conversation`/`t_chat_message` 已建

## 2. 后端：消息通知模块（spring-cloud-system）

- [x] 2.1 新增 `Message` 实体与 `MessageMapper`（MyBatis-Plus BaseMapper），字段对应 `t_message`
- [x] 2.2 新增 `NotificationService`：`notify(receiverId, senderId, eventType, targetType, targetId, targetTitle)` 写 `t_message` + Redis `INCR msg:unread:{receiverId}`；`getUnreadCount`（Redis 缺失时以 `COUNT(is_read=0)` 回源）
- [x] 2.3 新增 `NotificationRpcService`（Dubbo Provider，接口 + DTO 放 `spring-cloud-common-dubbo`，system 实现 `@DubboService`）：对 comment/article 暴露 `notify` 方法
- [x] 2.4 新增 `NotificationController`（`/api/system/messages`）：`GET ?page&size` 消息列表分页（倒序、未读高亮字段）、`GET /unread-count` 未读数、`PATCH /{id}/read` 单条已读（幂等）、`PATCH /read-all` 全部已读；全部接口校验消息归属当前登录用户（越权返回 403）
- [x] 2.5 事件埋点：`spring-cloud-comment` 的 `CommentServiceImpl` 在评论/回复落库后调用通知（评论写给文章作者 `ArticleRpcService.findAuthorId`、回复写给被回复人）；`spring-cloud-article` 在点赞/收藏/订阅专栏成功后调用通知；`spring-cloud-system` 的 `FollowServiceImpl` 在关注成功后调用通知——均 catch 精确异常，失败仅日志不影响主流程
- [x] 2.6 验收：`mvn clean install -DskipTests` 全量编译通过；curl 验证列表/未读/单条已读/全部已读接口均返回 `R<T>` code=200；关注/点赞事件触发通知（FOLLOW、LIKE）并正确计数

## 3. 后端：私信模块（spring-cloud-system）

- [x] 3.1 新增 `ChatConversation`、`ChatMessage` 实体与 Mapper（BaseMapper），字段对应 `t_chat_conversation`/`t_chat_message`
- [x] 3.2 新增 `ChatService` 核心逻辑：`send(dto, senderId)` 执行关注校验与条数限制；首条消息自动建会话（user_a<user_b 归一化）；写消息 + 更新会话 last_message_id/time/未读
- [x] 3.3 实现关注限制判定 `checkFollowRule(senderId, receiverId)`：未关注→拒绝"请先关注对方"；互关→放行；未互关且 `COUNT(会话内 sender 历史消息)≥1`→拒绝"仅可发送一条"；判定基于历史累计消息数实现严格防刷，规则对称复用
- [x] 3.4 新增 `ChatController`（`/api/system/chats`）：`GET /chats/conversations` 会话列表（对方昵称/头像/在线/最近消息/未读）、`GET /chats/conversations/{id}/messages?page&size` 历史分页、同路径 `?afterId=` 游标增量拉取、`POST /chats/messages` 发送、`PATCH /chats/conversations/{id}/read` 未读清零；校验会话归属本人
- [x] 3.5 新增 `ChatWebSocketConfig` + `ChatWebSocketHandler`（参照 `MonitorWebSocketConfig`）：握手时 Sa-Token 校验（token 取 URL query）并取 userId；连接建立/断开维护 Redis `chat:online:{userId}`（TTL 60s 兜底 + 心跳续期）；维护 userId→session 映射，新消息实时 push 给 receiver；发送失败仅日志，前端增量拉取兜底
- [x] 3.6 图片消息：补齐 MinIO 基础设施（docker-compose 服务 + .env 凭据 + application.yml `minio.*` 配置），新增 `FileService`/`FileController`（`POST /api/system/files/upload`，校验 JPG/PNG/WebP ≤5MB），`ChatMessage.image_url` 存返回 URL
- [x] 3.7 验收：`mvn clean install -pl spring-cloud-system -am -DskipTests` 通过；curl 验证陌生/未互关/互关/取关重关四种场景行为符合 spec（30004/30005/放行/仍拒）；WebSocket 连接 `/ws/chat` 验证实时推送成功

## 4. 后端：浏览历史（spring-cloud-article）

- [x] 4.1 新增 `ArticleBrowseHistory` Mongo Document + Service：写入用 upsert（唯一键 userId+articleId+browseDate，命中更新 browseTime），实现同日去重
- [x] 4.2 新增 `BrowseHistoryController`（`/api/article/browse-history`）：`POST` 记录（仅登录用户，失败静默）、`GET ?page&size` 分页查询（时间倒序、过滤 90 天内）
- [x] 4.3 新增 XXL-JOB 清理任务 `@XxlJob("browseHistoryCleanJob")`：每天删除 `browseTime < now()-90d` 的文档（复用现有 xxljob common 模块）
- [x] 4.4 验收：`mvn clean install -pl spring-cloud-article -am -DskipTests` 通过；curl 验证同日重复浏览合并（total 不变）、跨文章新增、分页查询正常

## 5. 后端：密码修改增强（spring-cloud-auth）

- [x] 5.1 `AuthController.updatePassword` 增加 `@OperationLog(module = "auth", operation = "UPDATE_PASSWORD")`（参照同类既有注解用法）
- [x] 5.2 验收：`mvn clean install -pl spring-cloud-auth -am -DskipTests` 通过；curl 验证修改密码成功（新旧相同拒绝/强度校验/改后强制重新登录 401/新密码可登录）

## 6. 前端：API 层（vue-web-ui/packages/api）

- [x] 6.1 新增 `src/services/message.ts`：消息列表/未读计数/单条已读/全部已读
- [x] 6.2 新增 `src/services/chat.ts`：会话列表/消息分页/游标增量/发送/未读清零 + 图片上传
- [x] 6.3 新增 `src/services/browseHistory.ts`：记录/分页查询
- [x] 6.4 补充 `packages/types/src/social.ts` 的消息/会话/私信消息/浏览历史 TS 类型（ID 一律 `string`）并在 index 导出
- [x] 6.5 验收：`pnpm typecheck` 通过

## 7. 前端：WebSocket 封装

- [x] 7.1 新增 `src/composables/useChatSocket.ts`：基于 `@vueuse/core` 的 `useWebSocket` 封装自动重连 + 心跳（ping/pong）+ 断线标记，暴露 `onMessage`/`reconnectAndCatchUp`（重连后触发游标增量拉取）
- [x] 7.2 验收：`pnpm typecheck` 通过

## 8. 前端：页面实现

- [x] 8.1 改造 `src/views/Messages.vue`：消息列表（分页加载、未读高亮、点击跳转目标页）、单条标记已读、一键全部已读、未读数与 NavBar 红点联动
- [x] 8.2 改造 `src/views/Chats.vue`：会话列表（在线状态/未读角标）+ 聊天窗口（文本/图片消息、滚动加载历史、实时接收推送、发送后回写）、图片上传调 MinIO
- [x] 8.3 改造 `src/views/dashboard/BrowseHistory.vue`：浏览历史分页列表（标题/时间倒序，点击跳详情）
- [x] 8.4 `src/views/ArticleDetail.vue`：打开详情页时上报浏览历史（需登录，静默失败）
- [x] 8.5 `src/components/NavBar.vue`：消息/私信入口未读红点（onMounted + 路由变化时拉取）
- [x] 8.6 `src/views/dashboard/Password.vue`：新增新密码强度校验（≥8 位含字母+数字 + 新旧不同）与两次输入一致校验
- [ ] 8.7 验收：`pnpm dev` 启动后浏览器实测消息/私信/浏览历史/改密四个页面功能（**由用户自行验证**）

## 9. 整体验证

- [x] 9.1 后端全量：`mvn clean install -DskipTests` 编译通过（含 checkstyle）
- [x] 9.2 前端类型：`pnpm typecheck` 通过；`pnpm lint` 因项目 ESLint 9 与旧 `.eslintrc.cjs` 不兼容（既有环境问题，非本次变更引入）未执行
- [x] 9.3 端到端（接口级）：关注/点赞事件生成通知并已读；私信四种关注限制场景、会话/分页/游标、WebSocket 实时推送、图片上传；浏览历史同日去重/跨天新增/分页；密码修改强制重新登录——全部经 curl/WS 实测通过（浏览器端到端由用户自行验证）