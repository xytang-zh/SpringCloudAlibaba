# Change P2 Proposal: fix-p2-frontend-notification-realtime

## 1. Why

本 Change 处理 B 类最后 2 条：**B-P2-11 消息未读数仅路由变化刷新（无实时推送）** 与 **B-P2-14 Markdown XSS 防护（核查后已实现，闭环）**。

| ID | 现状（探查证据） | 影响 |
|---|---|---|
| B-P2-11 | 前端 `NavBar.vue:87` msgUnread 仅登录后拉取 + 路由变化时刷新；`Messages.vue:53` getUnreadCount；后端 blog 仅 `NotificationController`（REST），**无任何推送通道**（无 WebSocket/SSE/轮询） | 新消息到达（私信/评论回复/通知）时顶栏红点不更新，用户必须切路由才看到，实时性差 |
| B-P2-14 | `ArticleMarkdown.vue:25` 已 `import DOMPurify from 'dompurify'`、`:113-122` `DOMPurify.sanitize(raw, { ALLOWED_TAGS: [...], ALLOWED_ATTR: [...] })`、`:142` `v-html` 输出；package.json 已声明 `dompurify ^3.4.12` | **XSS 防护已实现**（转义 + 白名单双保险），核查闭环即可 |

## 2. What Changes

### 2.1 B-P2-11 SSE 实时未读数（前后端）

**后端（spring-cloud-blog）：**
1. `NotificationController` 新增 `GET /api/blog/notifications/stream`（`SseEmitter`，需 `@SaCheckLogin`）：
   - 按 userId 注册 SseEmitter 到内存注册表（`ConcurrentHashMap<Long, SseEmitter>`，类 `NotificationSseRegistry` 或 controller 内部静态 map）
   - 心跳：每 30s 发 comment 心跳（防网关/代理断连）
   - onCompletion/onTimeout 清理注册表
2. 通知创建处（`NotificationServiceImpl` 或发私信/评论回复的 Service）成功后：若该用户有活跃 SSE 连接 → push 事件 `{type:'notification:unread-count', data: <最新未读数>}`（未读数经 getUnreadCount 查询或+1 增量）
3. RedisOperator 不涉及（内存注册表，实例级；blog 单实例部署适用，多实例需 Redis pub/sub——**本 Change 不做**，注释说明边界）

**网关：**
4. `spring-cloud-gateway application.yml`：SSE 路由（`/api/blog/notifications/stream`）需排除 O2 的全局 `response-timeout`（SCG 路由级 `metadata.response-timeout` 覆盖，如 1h），否则长连接被 PT5S 掐断

**前端（vue-web-ui）：**
5. `NavBar.vue`：登录后 `new EventSource('/api/blog/notifications/stream')`（经网关，自动带 Cookie？——**不**，Sa-Token 走 Authorization 头，EventSource 无法自定义 header → 用 `?token=` Query 参数方案（对齐 B-P1-07 Monitor WS 的 `encodeURIComponent` 方案 A，且网关 SaAuthWebFilter 需允许该路径带 token 查询参数鉴权——**需确认网关/下游是否支持 query token**；若不支持则临时方案：SSE 端点不经网关直连 blog 端口或用第二个短 TTL token）
   - 收到 `notification:unread-count` 事件 → 更新 msgUnread（**注意与 401 刷新队列协同**：SSE 401 时关闭重连，等路由刷新兜底）
   - onerror/onclose：指数退避重连（复用 useWebSocket 模式或简单 setTimeout 重连，上限 8 次）
6. `Messages.vue`：已读操作后本地 unreadCount 更新逻辑不变；SSE 事件到达时若在 Messages 页可同步刷新

### 2.2 B-P2-14 核查闭环（无代码改动）
- 证据：DOMPurify 白名单（ALLOWED_TAGS/ALLOWED_ATTR）+ renderHighlight 转义链路（search.ts:34-46）→ checklist 勾选 + 备注「已实现，核查通过」

## 3. Capabilities

- 新消息到达顶栏红点实时+1（无需切路由）
- 断线自动重连（上限 8 次，防无限空转）
- Markdown XSS 防护核查闭环

## 4. Impact / 兼容性

- SSE 端点新增：无破坏性；`/api/blog/notifications/stream` 在白名单之外（需登录）
- 网关路由级超时覆盖：仅 SSE 路由生效
- 内存注册表：blog 单实例适用；多实例需 Redis pub/sub（注明边界，本 Change 不做）
- 前端 EventSource：无新依赖（原生 API）

## 5. Non-Goals

1. ❌ 不引入 Redis pub/sub 多实例广播（单实例内存注册表，注释边界）
2. ❌ 不新增 npm 包（EventSource 原生）
3. ❌ 不改后端消息已读/未读计数接口语义（getUnreadCount 复用）
4. ❌ 不做全量消息推送（只推 unread-count 计数事件，消息内容仍按需拉取）
5. ❌ 不处理 SSE 与 401 刷新队列的深层协同（SSE 401 直接关闭，依赖路由刷新兜底）