# Design: Fix P1 Frontend K3 Social (B-P1-04 + B-P1-05 + B-P1-07)

## 1. Context（背景与约束）

### C1. 技术栈基线
- 状态管理：Pinia `useUserStore()`（token=Bearer 前缀串，userInfo=null 表示未拉取）
- 响应式：Vue 3 Composition API（ref/watch/computed/onMounted/onBeforeUnmount）
- API 层：`@sca/api`（userApi/articleApi/commentApi/monitorApi，TS 类型化）
- Token 存取：`@sca/utils` 封装 `getToken()` 读 `localStorage.access_token`（含 Bearer 前缀）
- 三问题共享约束：**不新增 npm 包、不改后端 API 签名、不破坏现有样式**

### C2. 调用点静态基线（grep 探查结果）

| 编号 | 文件 | 行号 | 问题点 |
|------|------|------|--------|
| B-P1-04 | `vue-web-ui/src/views/home/Follows.vue` | L36 | `const myId = userStore.userInfo?.id ?? ''` 空串兜底，L54 `onMounted(load)` 立即触发 |
| B-P1-05a | `vue-web-ui/src/components/ArticleCard.vue` | L74-L88 | `onLike`/`onFavorite` 无 CAS 锁，无旧值缓存，API 失败不回滚 |
| B-P1-05b | `vue-web-ui/src/views/ArticleDetail.vue` | L80-L97 | `toggleLike`/`toggleFavorite` 同上，连点并发 + 无回滚负数 |
| B-P1-05c | `vue-web-ui/src/components/CommentPanel.vue` | L167-L190 | `toggleLike` 有 liking[] 防重但回滚缺 `Math.max(prev.likeCount, 0)` 兜底负数 |
| B-P1-07a | `vue-web-ui/src/views/monitor/Monitor.vue` | L326-L327 | `new WebSocket(url)` URL 纯路径，无 token 参数 |
| B-P1-07b | `vue-web-ui/src/hooks/useWebSocket.ts` | L68-L76 | `scheduleReconnect()` 固定 `retryMs=3000`，无指数退避 |

### C3. 并发时序图（B-P1-05 复现原理）

```
User click×10 (间隔 50ms):
  ├─ onLike#1: isLiking=false → 乐观 UI+1 → API 发出 (pending)
  ├─ onLike#2: isLiking=false → 乐观 UI+1 → API 发出 (pending) ← 本应被 CAS 拦住
  ├─ ... 重复 8 次 ...
  └─ API#1 成功 (实际后端只+1)
  └─ API#2~10 失败 (重复提交或幂等去重)
     ↓
  回滚: UI = 10 - 9 = 1 (OK) 或 0 - 9 = -9 (BUG ← 旧值 0 回滚差)
```

### C4. 部署与回滚
- 纯前端变更：Vite HMR 秒级生效，pnpm build 产物 `dist/assets` 替换即可
- 回滚方案（按文件粒度）：
  - B-P1-04：revert Follows.vue 单文件（1 min）
  - B-P1-05：revert ArticleCard/ArticleDetail/CommentPanel 三文件（3 min）
  - B-P1-07：revert Monitor.vue + useWebSocket.ts 两文件（2 min）

## 2. Goals / Non-Goals

**G1：B-P1-04 零空串请求** — userInfo.id 为空（null/undefined/''）时 load() 直接 return；watch myId immediate 仅在非空时触发
**G2：B-P1-05 单请求 + 不负数** — 100ms 内连点 10 次 → Network count=1；DOM 计数 ≥ 0；catch 回滚一律 `Math.max(oldValue, 0)`
**G3：B-P1-07 WS 握手 101** — Upgrade 请求 URL Query 含 `token=Bearer%20...`；useWebSocket 重连退避 1s→2s→4s→8s 封顶

**Non-Goals**
- NG1：不实现点赞/收藏去重队列（CAS 单锁足够，队列复杂度 ROI 低）
- NG2：不实现 WS 子协议鉴权（Sec-WebSocket-Protocol），后端网关对 query token 支持已就绪
- NG3：不引入 lodash.debounce/throttle（ref 锁零依赖，更可控）
- NG4：不同步修复文章列表关注按钮（归属于独立 B-P2-01 作者主页关注态问题）

## 3. Decisions（重要设计决策）

### D1. B-P1-04：watch(myId) immediate 方案（而非 onMounted + await fetchUserInfo）

**Rationale**：
- `await userStore.fetchUserInfo()` 在组件内重复调用：Pinia fetchUserInfo 无缓存 flag，多组件 onMounted 并发会产生多次 `/auth/me` 请求（虽然后端幂等，但浪费流量）
- `watch(myId, immediate)` 与路由守卫已调用 `fetchUserInfo()` 的时机解耦：守卫先拉 → 立即触发；守卫未拉 → 等拉完触发；更健壮
- Alternatives：`onMounted(async () => { await userStore.fetchUserInfo(); load() })` → 重复请求 + 慢用户体验（白屏久）
- Tradeoff：load() 必须加内联 null guard（myId 为空 return），否则 immediate 首次触发时 undefined 仍可能被 `?? ''` 传参（0 成本）

### D2. B-P1-05：CAS 锁 + 缓存旧值 + Math.max 回滚（而非请求队列 / debounce）

**Rationale**：
- debounce 200ms：UI 反馈延迟，用户以为没点中，体验差
- 请求队列：复杂度高，需管理 abort controller，ROI < CAS
- CAS `isLiking=true` 直接 return：零延迟 UI 反馈（首次点击立即响应），后续点击静默，符合直觉
- `Math.max(old, 0)` 而非 `Math.max(current, 0)`：old 是点击前的真实后端对齐值，current 可能已被多次乐观修改漂移
- Alternatives：
  - 方案 A：只锁不回滚 → 失败后 UI 永远显示 +1（与后端不一致）
  - 方案 B：不缓存旧值，失败 -1 → 连点多次后回滚不准
- Tradeoff：代码量每个函数 +8~12 行，5 个函数 ~50 行新增，可接受

### D3. B-P1-05：响应驱动覆盖 UI（API 成功后用响应值 likeCount 覆盖）

**Rationale**：
- 高并发场景：用户 A + B 同时点赞同一篇，本地乐观 +1 = 101，但后端实际同时 +2 = 102，UI 显示 101 与后端差 1
- 响应覆盖：`toggleLike()` 返回 `{ liked: true, likeCount: 102 }` → 直接 `likeCount.value = res.likeCount`，永远对齐后端
- Alternatives：不覆盖（本地 ++ 就行）→ 数据漂移，用户刷新后数字突变（体验差）
- Tradeoff：需 `@sca/api` 返回类型对齐（若仅返回 boolean liked，则 fallback 到本地计数，不报错）

### D4. B-P1-07：方案 A Query Token（而非子协议 Sec-WebSocket-Protocol）

**Rationale**：
- 浏览器兼容性：所有浏览器（IE11+ / Safari 旧版）都支持 URL query；Sec-WebSocket-Protocol 在部分嵌入式 WebView 需手动转义
- 后端网关改造成本：Gateway GlobalFilter 读取 `exchange.request.queryParams['token']` 已在 `config-explain-gateway-auth-pom` Change 中铺垫（已兼容读 Header OR Query）
- 子协议方案 B 格式：`['base64url.bearer.authorization.k8s.io.' + btoa(token)]` 需处理 btoa Unicode 异常（中文 token 罕见但理论存在），用 `encodeURIComponent` 更稳
- Alternatives：子协议方案 B → 兼容性不如 query，且需前后端同时改 subprotocol 解析
- Tradeoff：URL 中出现 Bearer token（可被浏览器历史/代理日志记录）→ WS 走 WSS（HTTPS 同源）链路加密，风险等同于 Authorization Header（中间人攻击同样能看到 Header）

### D5. useWebSocket 指数退避（而非固定 3s）

**Rationale**：
- 固定 3s 重连：后端 WS 服务挂了重启需 30s → 10 次重连 30s，前端每秒 1/3 次请求，1000 在线 = 333 QPS 雪崩
- 指数 1s→2s→4s→8s：30s 内仅 ~5 次重连，QPS 降 60%；恢复后 onopen 立即清零重试次数（不影响下次断开的快速首连）
- Alternatives：线性退避 1s→2s→3s→4s → 封顶前不如指数省流量，且无 8s 封顶易失控
- Tradeoff：首次断开重连 1s（比原 3s 更快），但 8s 封顶后平均重连频率与原方案接近（长期稳态相当）

## 4. 三章两拍验收脚本（设计自检脚本）

### 4.1 第一章：代码静态断言（grep 验证）

```powershell
cd d:\WorkSpace\Projects\sca-fullstack-lab\vue-web-ui

# B-P1-04 断言 1：Follows.vue 使用 watch myId immediate
Get-Content src\views\home\Follows.vue | Select-String -Pattern "watch.*myId.*immediate.*true"
# 预期：至少 1 条命中

# B-P1-04 断言 2：load() 函数含空 ID return
Get-Content src\views\home\Follows.vue | Select-String -Pattern "loading.value = false; return"
# 预期：至少 1 条命中（myId 为空时提前退出）

# B-P1-05 断言 3：5 个点赞/收藏函数含 CAS 锁 isLiking / isFavoriting 判断
Get-Content src\components\ArticleCard.vue | Select-String -Pattern "isLiking.value|isFavoriting.value"
Get-Content src\views\ArticleDetail.vue | Select-String -Pattern "isLiking.value|isFavoriting.value"
Get-Content src\components\CommentPanel.vue | Select-String -Pattern "Math.max.*likeCount.*0"
# 预期：ArticleCard ≥2 条，ArticleDetail ≥2 条，CommentPanel ≥1 条

# B-P1-05 断言 4：回滚均使用 Math.max(..., 0)
Get-Content src\components\ArticleCard.vue, src\views\ArticleDetail.vue, src\components\CommentPanel.vue | Select-String -Pattern "Math.max.*0"
# 预期：总共 ≥5 条命中（3 点赞 + 2 收藏）

# B-P1-07 断言 5：Monitor.vue WS URL 含 token query
Get-Content src\views\monitor\Monitor.vue | Select-String -Pattern "token=.*encodeURIComponent"
# 预期：至少 1 条命中

# B-P1-07 断言 6：useWebSocket 指数退避 2**retryAttempts
Get-Content src\hooks\useWebSocket.ts | Select-String -Pattern "2\*\*retryAttempts|Math.min.*8000"
# 预期：至少 1 条命中
```

### 4.2 第二章：手工验证（浏览器断言）

```bash
# B-P1-04 复现验证：
# 1. 清空 localStorage，登录 → 立即浏览器手动刷新 F5 进入 /home/follows
# 2. 打开 DevTools Network → 过滤 following/followers
# 预期：请求 URL 不含 userId= 空串（首屏 0 空请求）；userInfo 拉完后 1 条请求，用户列表正常

# B-P1-05 复现验证：
# 1. 打开任意文章详情页（确保有点赞按钮）
# 2. 打开 DevTools Network → Slow 3G 模拟
# 3. 100ms 内连点点赞 10 次（快速鼠标狂点）
# 预期：Network toggleLike 请求数 = 1；按钮禁用变灰 1 次；UI 点赞数 ≠ 负数；计数最终与刷新后一致

# B-P1-07 复现验证：
# 1. 管理员登录进入 /home/monitor
# 2. DevTools Network → WS 过滤 → 点击 monitor WS 请求 → Headers 标签
# 预期：General Status Code = 101 Switching Protocols；Request URL 包含 ?token=Bearer%20
# 3. 手动断网（DevTools Offline）→ 等 9 秒恢复联网
# 预期：Console 时间戳：断网→首连 1s，二连 2s，三连 4s，...（指数退避），恢复后 101 成功
```

### 4.3 第三章：质量门禁

```powershell
cd vue-web-ui
pnpm typecheck   # vue-tsc --noEmit → 0 error
pnpm build       # vite build → built in Xs，0 error
```
