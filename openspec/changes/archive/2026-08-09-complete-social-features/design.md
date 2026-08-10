## Context

项目现状（详见 proposal.md §What Changes）：`Messages.vue`、`Chats.vue`、`BrowseHistory.vue` 均为占位页，后端无消息/私信模块与浏览历史接口。已具备的复用基础：

- **关注关系**：`t_follow` 表与 `FollowController` 已完整实现（spring-cloud-system），是私信关注限制的数据基础
- **WebSocket 先例**：网关已有 `lb:ws://spring-cloud-system` 路由（`monitor-ws`），system 服务已有 `MonitorWebSocketConfig` 端点，私信 WS 可完全照此模式
- **服务间调用**：已用 Dubbo RPC（system 暴露 `UserRpcService` 供 auth 消费），通知中心跨服务可复用 Dubbo
- **前端 WS 工具**：已依赖 `@vueuse/core`，其 `useWebSocket` 可直接封装重连与心跳
- **基建**：`spring-cloud-common-redis`（Redisson）、`spring-cloud-common-mongo`、MinIO 均可用；`@OperationLog` 注解在 common-web 已就绪

## Goals / Non-Goals

**Goals:**
- 三个占位页全部落地真实数据，打通"事件产生 → 通知/私信 → 前端展示"完整链路
- 私信关注限制严格满足"未互关仅 1 条、取关重关不重置、互关解除"
- 保持简化架构：不新增服务，全部并入现有 5 服务

**Non-Goals:**
- 不做私信与消息通知的融合（两套独立未读体系）
- 不引入 MQ（RabbitMQ/Kafka）做异步事件——用 Dubbo 直调 + 容错，避免新增中间件
- 不做 WebRTC/音视频等富媒体会话

## Decisions

### D1：通知中心与私信并入 spring-cloud-system，浏览历史并入 spring-cloud-article

通知的 6 类事件接收方均为用户，与用户/关注同域（system）；私信与关注强相关亦在 system。浏览历史记录的是文章浏览行为，与文章同域（article），避免跨服务书写用户数据。

**替代方案**：新建独立 `chat`/`notification` 服务 → 违背"后端简化整合"方向，且本期无需独立伸缩。

### D2：跨服务通知事件用 Dubbo RPC（同步 + 容错），不引入 MQ

通知事件产生于 comment（评论/回复）、article（点赞/收藏/订阅）、system（关注）三处。在 system 定义 `NotificationRpcService`（Provider），comment/article 作为 Consumer 注入调用。调用采用 try-catch 精确捕获兜底：通知生成失败仅记录错误日志，**不得影响评论/点赞/订阅主流程**。

```
评论/点赞/收藏/订阅 事件
   │（Dubbo NotificationRpcService.notify()）
   ▼
system 通知中心（NotificationService）
   ├─ 写 t_message（MySQL）
   ├─ Redis INCR 未读数 msg:unread:{userId}
   └─ 返回 void（失败仅日志，不抛给主流程）
```

**替代方案**：引入 MQ 异步削峰 → 新增中间件与运维成本，本期事件量级（学习项目）无需。留作后续优化点。

### D3：通知未读数以 Redis 为准、MySQL 为持久化快照

- Redis：`msg:unread:{userId}`（String 计数），事件产生 `INCR`，标记已读 `DECR`（下限 0），全部已读 `DEL`
- MySQL `t_message.is_read` 为权威详情；首次查询某用户未读数时若 Redis 缺失，以 `COUNT(*) WHERE receiver_id=? AND is_read=0` 回源重建
- 消息列表分页查 MySQL（`receiver_id` + `is_read` + `created_time` 复合索引）

### D4：私信表结构与会话唯一性

```
t_chat_conversation                       t_chat_message
  id            bigint PK                   id            bigint PK
  user_a        bigint（会话双方较小方）      conversation_id bigint FK
  user_b        bigint（较大方）             sender_id     bigint
  last_message_id  bigint                   receiver_id   bigint
  last_message_time datetime                msg_type      TINYINT(1文本/2图片)
  unread_a      int（user_a 未读）            content       varchar(2000)
  unread_b      int（user_b 未读）            image_url     varchar(255)
  created_time  datetime                    created_time  datetime
  UNIQUE(user_a, user_b)
```

- 会话双方按 userId 排序归一化（user_a < user_b），保证唯一索引生效、双向定位同一会话
- 未读：Redis `chat:unread:{userId}` 缓存会话未读（hash 或 per-conversation），DB 字段持久化兜底，打开会话后双写清零
- 消息 ID 用雪花 ID，天然递增，作为增量拉取游标
- 图片：`image_url` 存 MinIO 返回的 URL，复用现有对象存储上传接口

### D5：私信关注限制的判定（严格防刷）

判定逻辑（发送方 A → 接收方 B）：

```
followExists(A→B) ?  ──否──► 拒绝："请先关注对方后再发送私信"
        │是
mutualFollow(A,B) ?  ──是──► 允许发送（不限条数）
        │否
COUNT(t_chat_message WHERE conversation_id=? AND sender_id=A) ≥ 1 ?
        │是──► 拒绝："双方尚未互相关注，仅可发送一条私信"
        │否──► 允许发送
```

- **严格防刷的关键**：条数判定基于"会话内 A 累计发给 B 的历史消息数 COUNT"，而非"当前是否关注"。取关重关不影响累计数，故无法重置额度
- 并发安全：未互关时发送窗口极小，COUNT 判定 + 事务内写消息，可接受；极端并发可用 `t_chat_message` 上 `(conversation_id, sender_id)` 部分唯一约束兜底（允许 1 条时唯一，互关后放开——通过应用层判断，不加 DB 约束，避免互关后写入冲突）
- 规则对称：B 回复时以 B 为发送方执行同一判定函数

### D6：WebSocket 实时推送（推拉结合）

```
前端                   网关(8080)                  system 服务
  │  wss://host/ws/chat?token=xxx  │   Path=/ws/chat/**    │
  │ ─────────────────────────────► │ ────────────────────► │ ChatWebSocketHandler
  │                                │   lb:ws://system      │ 握手:Sa-Token 校验 token
  │                                │   StripPrefix=0       │ 连接建立:Redis set chat:online:{userId}
  │                                │                       │ 断开:Redis del / TTL 兜底
  │◄───────────────────────────────│◄───────────────────── │ 新消息:查找 receiver 在线则 send
```

- **主通道**：`ChatWebSocketHandler`（参照 `MonitorWebSocketConfig`），按 userId 维护会话映射，新消息实时推送
- **兜底通道**：`GET /api/system/chats/{conversationId}/messages?afterId={游标}` 增量拉取，断线重连后补拉游标之后消息，保证不丢不重
- **在线状态**：Redis `chat:online:{userId}`，连接建立写入（TTL 60s 防异常断开残留），心跳续期，断开删除
- **鉴权**：token 经 URL query 传入（WS 握手无法带自定义头），握手时用 Sa-Token 校验并取出 userId；存在 token 落入日志的风险，网关 TraceId Filter 不记录 query，风险可控，见 R3
- **前端**：基于 `@vueuse/core` 的 `useWebSocket` 封装 `useChatSocket`，内置自动重连 + 心跳（ping/pong）+ 断线标记，重连成功后触发增量拉取

### D7：浏览历史的同日去重与清理

- MongoDB 集合 `article_browse_history`，文档：`{ userId, articleId, articleTitle, authorId, browseTime, browseDate(yyyy-MM-dd) }`
- 唯一索引 `(userId, articleId, browseDate)`，写入用 **upsert**：命中则更新 `browseTime`，未命中则插入——天然实现"同日去重、时间取最近"
- 跨天浏览因为 `browseDate` 不同 → 唯一索引不冲突 → 生成新记录，符合 spec
- 保留 90 天：查询接口 `WHERE browseTime >= now()-90d` 过滤；XXL-JOB 定时任务（复用现有执行器）定期 `deleteMany(browseTime < now()-90d)`
- 记录接口由前端 `ArticleDetail.vue` 打开详情页时调用，`POST /api/article/browse-history`；失败静默（不影响浏览）

### D8：密码修改增强

- `AuthController.updatePassword` 补 `@OperationLog(module = "auth", operation = "UPDATE_PASSWORD")`（参照现有 `LOGOUT` 用法，spring-cloud-auth AuthController.java:69）
- 前端 `Password.vue`：提交前校验新密码强度（≥8 位且含字母与数字）与两次输入一致，后端 DTO `@Pattern` 校验保持兜底

## Risks / Trade-offs

- **[R1] 通知事件跨服务失败** → Dubbo 调用 try-catch 精确捕获 + 日志，失败不回滚主流程；通知偶发丢失可接受，后续可升级 MQ
- **[R2] 未互关"仅 1 条"的并发竞态** → 学习项目并发量低，COUNT 判定 + 事务可接受；极端场景可加 Redis 分布式锁（Redisson 已就绪）兜底
- **[R3] WS 握手 token 经 URL 传递可能入日志** → 网关 TraceId Filter 不记录请求 query；token 有效期短；页面关闭即断开。后续可升级 subprotocol header 方案
- **[R4] 两套未读体系（通知红点 + 私信红点）** → 前端路由守卫分别拉取，NavBar 分两个入口展示，避免混淆
- **[R5] 严格防刷依赖历史消息 COUNT** → 数据库查询量可控（会话维度），配合 `(conversation_id, sender_id)` 索引

## Migration Plan

1. 后端：system 新增 Flyway 迁移创建 `t_message`/`t_chat_conversation`/`t_chat_message`；article 新增 Mongo 集合初始化
2. 网关新增 `/ws/chat/**` 路由（参照 `monitor-ws`）
3. 前端 `packages/api` 新增 message/chat/browseHistory 模块，改造三个占位页
4. 回滚：仅新增表与接口，不修改既有表结构与接口行为，可随时停用新路由回退

## Open Questions

- 私信图片上传的尺寸/格式限制（默认：单张 ≤5MB，JPG/PNG/WebP）——实现时按 MinIO 现有能力对齐即可，不影响 spec
- 通知列表单页条数与前端分页策略（默认 20 条/页，滚动加载）——实现细节，不影响行为契约