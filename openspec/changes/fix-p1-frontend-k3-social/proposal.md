# Proposal: Fix P1 Frontend K3 Social (B-P1-04 + B-P1-05 + B-P1-07)

## 1. Why（问题/机会陈述）

### 问题 B-P1-04：关注页 userInfo 未加载处理缺失导致空串传参

| 字段 | 内容 |
|------|------|
| **根因（一句话）** | `Follows.vue:L36` 用 `userStore.userInfo?.id ?? ''` 直接取 ID，`onMounted(load)` 在 userInfo 尚未 `fetchUserInfo()` 完成时就触发，将空字符串 `''` 传给 `userApi.following('')` / `userApi.followers('')`，后端 userRpcService.getUserProfileByUsername('') 因入参为空返回 400 或空列表 |
| **当前表现** | 登录后刷新 `/home/follows` → Network 面板可见 1 条 `following?userId=` 或 400 错误请求；页面白屏或展示空态（实际有关注用户），需等 userInfo 拉完手动切 Tab 才能正确加载 |
| **预期表现** | userInfo 未就绪时 `load()` 直接 return（loading=false）；等 `userInfo.id` 变化为非空值后自动触发 `load()`；**不再产生任何空串入参请求** |
| **影响面** | 关注页首屏、新登录用户、慢网环境下 userInfo fetch 延迟时 |

### 问题 B-P1-05：点赞/收藏乐观更新防并发不完善，计数可错乱负数

| 字段 | 内容 |
|------|------|
| **根因（一句话）** | ArticleCard/ArticleDetail/CommentPanel 三处点赞/收藏均**无本地 CAS 锁**，快速连点（100ms 内 5~10 次）会触发多次 API 并发；部分实现（ArticleDetail）无乐观更新缓存旧值，失败时 UI 已被 ++/-- 多次，出现 `likeCount = -3` 等负数，与后端真实计数不一致 |
| **当前表现** | 慢速网络下狂点赞按钮 → Network 可见 10 条并发 toggleLike；UI 点赞数先 +10 然后因后端实际只生效 1 条回滚，但回滚不兜底负数，最终显示 `-9`；CommentPanel 虽有 `liking[]` 数组，但仅对单评论维度防重，未对本地计数回滚做 Math.max |
| **预期表现** | 100ms 内连点 10 次 → **仅 1 条 API 请求发出**（CAS 锁住直接 return）；失败回滚 UI 计数 **>= 0**（`Math.max(old, 0)`）；API 成功后如响应含 likeCount/favorCount 字段，**用响应值覆盖 UI**，不再依赖本地 ++ 两端漂移 |
| **影响面** | ArticleCard（首页/搜索/作者主页文章列表）、ArticleDetail（详情页）、CommentPanel（评论区），共 3 处点赞 + 2 处收藏（5 个函数同修） |

### 问题 B-P1-07：监控页 WebSocket 连接 URL 未携带 Token 鉴权

| 字段 | 内容 |
|------|------|
| **根因（一句话）** | `Monitor.vue:L326-335` 调用 `useWebSocket({ url: '/ws/monitor' })` **未携带任何登录态**；BFF 网关 Sa-Token 的 `SaAuthWebFilter` 对 `/ws/**` 路径无法读取 HTTP Header（WS Upgrade 请求浏览器不允许自定义 Authorization），导致会话为空，返回 401 或推送空数据 |
| **当前表现** | 管理员进入监控页 → WS Upgrade 请求 Header 无 Authorization；Network 可见 401 或 WS 立即 close；实时大盘永远停留在首次 HTTP 兜底快照，不推送实时数据 |
| **预期表现** | WS URL 拼接 `?token=Bearer%20xxx`（query 方案 A，不依赖 Sec-WebSocket-Protocol）；网关 filter 读取 query.token 转 Sa-Token 会话；握手 101 成功并持续推送；useWebSocket 重连退避 1s→2s→4s→8s 上限；组件 `onBeforeUnmount` 手动 close 避免内存泄漏 |
| **影响面** | 监控页实时大盘（管理员运维核心功能）、useWebSocket hook（Chat 等其他未来 WS 功能） |

## 2. What Changes（变更范围）

### 2.1 B-P1-04：Follows.vue 等 userInfo 再请求
1. `Follows.vue:L32-46` `load()` 函数入参加 null 保护：
   - `myId` 取 `userStore.userInfo?.id`，若空 → `loading.value = false; return`（不发请求）
2. `Follows.vue:L1-10` imports 加 `watch` + `computed`，新增：
   - `const myId = computed(() => userStore.userInfo?.id)`
   - `watch(myId, (v) => v && load(), { immediate: true })`
3. 删除 `onMounted(load)`（改由 watch immediate 触发），避免重复触发

### 2.2 B-P1-05：点赞/收藏 CAS 锁 + 回滚不负数 + 响应驱动（5 个函数）

#### 2.2.1 ArticleCard.vue（`onLike` / `onFavorite`）
- 引入 `isLiking = ref(false)` / `isFavoriting = ref(false)` CAS 锁
- 点击先判锁 → true 直接 return
- 乐观更新前缓存旧值：`const old = likeCount.value`
- 调 API + UI 乐观更新：`likeCount.value = old + 1`
- catch 回滚：`likeCount.value = Math.max(old, 0)`
- finally 解锁：`isLiking.value = false`
- onFavorite 同模板（`favoriteCount` / `isFavoriting`）

#### 2.2.2 ArticleDetail.vue（`toggleLike` / `toggleFavorite`）
- 同上 CAS 锁 + 旧值缓存 + 回滚 >=0
- 响应驱动：若 `articleApi.toggleLike()` 返回值含计数字段，**直接用响应值覆盖**
- Button disabled 绑定 `isLiking` 防视觉可点

#### 2.2.3 CommentPanel.vue（`toggleLike` 单独优化）
- 保留现有 `liking[]` 评论级防重 + 新增 `oldValue` 缓存：
  - 回滚 `comment.likeCount = Math.max(prev.likeCount, 0)`（兜底负数）
  - 响应驱动：`toggleCommentLike(id)` 若返回 likeCount 则覆盖
- 按钮 disabled 绑定已存在 `liking.includes(id)`（保留不变，只需补齐回滚 Math.max）

### 2.3 B-P1-07：WS 带 Token + 重连退避
1. `Monitor.vue:L325-335` WS URL 拼接 token query：
   - `const rawToken = userStore.token || getToken()`（Pinia + localStorage 双源兜底）
   - URL：`/ws/monitor?token=${encodeURIComponent(rawToken)}`
2. `useWebSocket.ts` hook 增强：
   - 重连退避：`scheduleReconnect()` 改为 `retryAttempts++`，delay = `Math.min(1000 * 2**retryAttempts, 8000)`（1s→2s→4s→8s 封顶）
   - 连接成功 onopen 时重置 `retryAttempts = 0`
   - `onerror/onclose` 触发退避重连，manualClosed=true 时不再重连
   - 现有 `onBeforeUnmount` 关闭逻辑保留（已 OK）

## 3. Capabilities（新/增强能力）
- B-P1-04：Follows 页刷新 Network **0 条空串请求**；userInfo 就绪后自动加载
- B-P1-05：连点 10 次 → 仅 1 条 API（Chrome DevTools Network 可见）；计数永远 ≥ 0
- B-P1-07：WS Upgrade 请求 URL 含 `?token=Bearer%20...`（DevTools Headers Query String 可见）；握手 101 成功；断网重连 1s→2s→4s（Console log 时间戳差可验）

## 4. Impact（影响面）

| 模块 | 影响程度 | 兼容性 | 说明 |
|------|----------|--------|------|
| Follows.vue | 小 | 向后兼容 | 仅改触发时机，登录态就绪后行为 100% 同旧版 |
| ArticleCard.vue | 中 | 向后兼容 | 点赞/收藏按钮 + disabled 态；快速点击体验更顺，无负数 |
| ArticleDetail.vue | 中 | 向后兼容 | 同 ArticleCard，含收藏 |
| CommentPanel.vue | 小 | 向后兼容 | 仅补 Math.max 回滚，liking[] 机制保留 |
| useWebSocket.ts | 中 | 轻微增强 | 固定 3s 重连 → 指数退避（最大 8s），更稳更省流量 |
| Monitor.vue | 小 | 修复性变更 | WS URL 加 query，无 token 时（未登录）仍返回 401（属预期，监控页需管理员登录） |

## 5. Non-Goals（明确不做）
1. ❌ 不修改 `@sca/api` 的点赞/收藏/WS 接口签名（后端不变，仅前端修）
2. ❌ 不引入任何新 npm 包（ws/use-ws 等，零依赖）
3. ❌ B-P1-05 不同步修复 Follows 页关注按钮（用户要求仅点赞/收藏，关注走 Follows.vue 页面独立 Follow 按钮，不在 K3 范围）
4. ❌ 不实现 WS 子协议方案 B（Sec-WebSocket-Protocol base64），统一走方案 A query token（兼容性最好）
5. ❌ 不修复 B-P2-13 useWebSocket 无限重连上限（本次仅加指数退避，8s 封顶属"有限"）
