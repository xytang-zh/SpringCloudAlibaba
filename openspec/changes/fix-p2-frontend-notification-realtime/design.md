# Change P2 Design: fix-p2-frontend-notification-realtime

## Context

### 相关红线/规范
- 后端三红线（0 @Autowired / 0 RuntimeException / 0 catch Exception）
- 前端 TS strict 0 any、禁止裸 catch、禁止新增 npm 包
- 网关不得透传 Token 到下游（只透传 X-Login-Id）

### 现状证据（探查 file:line）

| 项 | 文件 | 锚点 |
|---|---|---|
| 未读数前端 | `vue-web-ui/src/components/NavBar.vue` | `:29` n-badge msgUnread、`:84-88` 刷新未读红点（登录后 + 路由变化） |
| 未读数前端 | `vue-web-ui/src/views/Messages.vue` | `:51-53` 刷新未读计数、`:70` 单条已读 -1、`:81` 全部已读归零 |
| 通知后端 | `spring-cloud-blog/.../NotificationController.java` | REST 端点（无推送通道） |
| 未读数 API | `vue-web-ui/packages/api/src/services/`（message.ts 或 notification.ts） | 需确认 getUnreadCount 路径 |
| WS query token 先例 | `vue-web-ui/src/views/monitor/Monitor.vue` | `:344-348` `?token=${encodeURIComponent(rawToken)}`（方案 A，Sa-Token 支持 query 解析） |
| XSS 防护 | `vue-web-ui/src/components/ArticleMarkdown.vue` | `:25` DOMPurify import、`:113-122` sanitize 白名单（ALLOWED_TAGS/ALLOWED_ATTR）、`:142` v-html |
| XSS 依赖 | `vue-web-ui/package.json` | `:25` dompurify ^3.4.12 |
| 网关 | `spring-cloud-alibaba/spring-cloud-gateway/src/main/resources/application.yml` | blog 路由；O2 将加全局 response-timeout PT5S（SSE 需路由级覆盖） |

## Goals
- **G1**：blog 新增 SSE 未读数推送端点（需登录）
- **G2**：通知创建时推送 unread-count 事件
- **G3**：NavBar EventSource 订阅实时更新红点（断线重连上限 8 次）
- **G4**：网关 SSE 路由超时排除（若 O2 已落地）
- **G5**：B-P2-14 核查闭环

## Decisions

### D1: 通道选 SSE（非 WebSocket/轮询）
- SSE 是单向服务器推送标准，本场景（服务端 → 一个客户端）天然匹配；EventSource 原生 API 零依赖
- 复用 Monitor WS 已验证的 query token 方案（`?token=`），Sa-Token 支持 query 解析
- 轮询（30s）不满足「实时」语义；WebSocket 双向通道对通知场景过重

### D2: 后端 SSE 实现（blog 单实例内存注册表）
```
NotificationSseRegistry（新类，@Component）：
  ConcurrentHashMap<Long, SseEmitter> registry
  register(userId, emitter)：超时 1h，onCompletion/onTimeout/onError 移除
  pushUnreadCount(userId, count)：emitter.send({type:'notification:unread-count', data: count})，send 失败移除
NotificationController 新增：
  @GetMapping("/notifications/stream") + @SaCheckLogin
  → registry.register(StpUtil.getLoginIdAsLong(), new SseEmitter(1h)) + 心跳定时器（30s comment）
通知创建方（NotificationServiceImpl 创建通知处）：
  → 查最新未读数（countUnread 复用）→ registry.pushUnreadCount(userId, count)
```
- 心跳：SseEmitter 每 30s send comment（防网关/代理空闲断连）
- 多实例边界：内存注册表仅本实例；多实例部署需 Redis pub/sub（Non-Goal，注释说明）
- 红线：SseEmitter 相关 catch 只 catch 具体异常（CompletionException/IOException 等），不 catch Exception

### D3: 网关 SSE 超时排除
- O2 全局 `response-timeout: PT5S` 落地后，SSE 长连接会被掐断。SCG 路由级覆盖：blog 路由或单独 SSE 路由配置 `metadata.response-timeout: 3600000`（1h，毫秒）
- 若 O2 未落地（顺序问题），本 Change 仍加 metadata（无副作用）
- **执行时**：确认 blog 路由是否自动匹配 `/api/blog/notifications/stream`（StripPrefix=2 → 下游 /notifications/stream），若 blog 路由是 `/api/blog/**` 通配则 metadata 直接加在该路由上

### D4: 前端 EventSource 生命周期
```
NavBar.vue：
  watch isLoggedIn → 登录后创建 EventSource(`${baseUrl}/api/blog/notifications/stream?token=${encodeURIComponent(rawToken)}`)
  onmessage：JSON.parse → type==='notification:unread-count' → msgUnread.value = data（与后端权威值对齐，不做本地 +1 猜测）
  onerror/onclose：指数退避重连（1s→2s→4s→8s 封顶，对齐 useWebSocket），连续 8 次失败停止（对齐 B-P2-13 模式）
  onBeforeUnmount：close() + 清理（防内存泄漏，CLAUDE.md 强制）
```
- baseUrl 从环境变量 `VITE_GATEWAY_BASE_URL`（或 Monitor.vue 同款来源，执行时对齐）
- 不引入新组合式函数文件：逻辑内联 NavBar（或抽 `useSseUnread` hooks——执行时视复杂度，≤30 行内联）

### D5: B-P2-14 核查闭环
证据链：DOMPurify.sanitize 白名单（转义 + 允许标签/属性白名单）+ renderHighlight（search.ts:34-46 先整体转义再替换 em）+ package.json 依赖声明 → 无代码改动，checklist 勾选注明。

## 三章两拍验收

### 三章（静态断言）
- 章 1：`grep -n "SseEmitter\|notifications/stream" spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/controller/NotificationController.java` 命中；`grep -rn "notification:unread-count" spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/` 命中（注册表 + 推送方）
- 章 2：`grep -n "EventSource" vue-web-ui/src/components/NavBar.vue` 命中；`grep -n "notification:unread-count" vue-web-ui/src/components/NavBar.vue` 命中
- 章 3：`grep -n "response-timeout" spring-cloud-gateway/src/main/resources/application.yml` 命中（SSE 路由 3600000）

### 两拍 curl/手测
- 拍 1：登录 → `curl -N http://localhost:8080/api/blog/notifications/stream?token=$AT` 保持连接；另一终端触发通知（如给该用户发私信/评论回复）→ SSE 流收到 `notification:unread-count` 事件
- 拍 2：前端登录后顶栏红点显示未读数；新消息到达 → 红点实时变化（不切路由）；浏览器 Network 面板确认 EventSource 连接 + 心跳

## 门禁
- 后端：`mvn -pl spring-cloud-services/spring-cloud-blog -am compile -DskipTests checkstyle:check -q`
- 前端：`pnpm typecheck` + `pnpm build`
- 红线自检：后端新增 0 @Autowired / 0 RuntimeException / 0 catch Exception；前端 0 any / 0 裸 catch

## 冲突文件提示
- `spring-cloud-gateway/src/main/resources/application.yml`：O1（白名单 /api/blog/enums）、O2（限流/超时）都改——**P2 必须等 O1/O2 提交后执行**
- `NotificationController.java`：O1 未触碰（O1 只改 system EnumController），无冲突
- `NavBar.vue`：N1（登出 scrollTo）、N2（字号）都改——P2 等第一波提交后执行