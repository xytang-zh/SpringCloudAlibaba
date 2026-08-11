# Change E Design: fix-p0-frontend-token-refresh

## Context

1. **OpenSpec 项目**前端三条红线**（config.yaml §1.1）：
   - 红线 1：**禁止** `@sca/api` / `@sca/types` / `@sca/utils` 引入 `import router from 'vue-router'`（或任何 application 层的 `@/router` / `#/router`），任何 SPA 跳转必须通过 `registerRedirectHandler(fn)` 回调注入（B-P0-05 已交付）。
   - 红线 2：**禁止**新增任何 npm 包（包管理器变动 / pnpm-lock.yaml 新增依赖）；`axios` + `@sca/utils` 已提供全部基础设施。
   - 红线 3：request.ts 架构保持「业务错误处理回调注入」模式：`registerMessageHandler` 与 `registerRedirectHandler` 是唯一 UI / Router 出口，不可直接在拦截器内 `window.$message` 或直接 `router.push`。

2. **存储契约（后端 C-P1-03 交付）**：
   - 后端刷新端点 `POST /api/auth/refresh` → 入参 `{ refreshToken: string }`（skipAuth 白名单，`Sa-Token 不鉴权）。
   - 返回 `R<LoginVO>`：code=200 → data.tokenName,data.tokenValue, data.expiresIn, data.refreshToken?（新 rotate refresh）；code=21010 → Refresh Token 无效或过期 → 前端视为不可恢复。
   - 后端 RefreshToken 一次性消费（Redis getAndDelete 原子），并发双次返回 21010，前端只能清登录态跳登录。

3. **现有拦截器行为**：
   - 命中 `LOGIN_REQUIRED_CODES`（21005/06/07/08/09/10, 29001/02）或 HTTP 401 兜底 → 当前直接 clearToken + redirectToLogin。
   - 刷新触发：21007 Token 过期、29001/02 网关无效 7/9 最常见。
   - skipAuth 跳过 Authorization 头（登录/注册/captcha/refresh 自身）。

4. **并发 race 复现路径**：
   - DashboardLayout onMounted 并发 request.get('/auth/me') + getMenus + getStats + getArticlesList + getMessages 5 个请求，在 30min 节点 30s 窗口内，全部 401。

## Goals / Non-Goals

**Goals：
- G1：单实例并发 N 个接口 401 时，**只发起 1 次 `/api/auth/refresh` 调用（isRefreshing 锁）。
- G2：刷新成功后，N 个并发请求自动回放（Authorization 用新 Token，保持原 Promise 链 resolve。
- G3：刷新失败（网络异常、或返回 21010）时，**只跳转 1 次**登录页 + 只 clearToken 1 次，并发队列统一 reject。
- G4：被踢/禁用/锁定/refresh 本身报错 code 不进入刷新分支（直接走原 clearToken + 跳登录）。
- G5：完全遵守三条红线，0 新 npm 包；0 import router；0 window.router；所有跳转 message 全部通过回调。

**Non-Goals**：见 Proposal §5（主动刷新 / WS 刷新 / 队列持久化 / jti / 多次重试）。

## Decisions

### D1：刷新触发条件（3 AND 分支）

在 error 分支命中后先判断：

```ts
// 伪代码：
function shouldTryRefresh(config, r, status) → boolean
  →  skipAuth? true → false;
  →  refreshTokenEmpty? → false;
  →  status === 401 OR (r && r.code ∈ {21007,21009,29001,29002}) → true;
  →  r && r.code ∈ {21005,21006,21008,21010} → false (不可恢复，直接跳）
```

### D2：Refresh 接口**必须**传 `{ skipErrorHandler: true, skipAuth: true }`

- skipErrorHandler：否则 refresh 失败 code 若返回 21010，统一错误会被 `handleBizError` 再次命中 LOGIN_REQUIRED_CODES → 无限递归 redirect；必须由拦截器内自行处理失败结果；
- skipAuth：refresh 端点白名单，若误传 Authorization（Bearer 过期）后端网关会直接 401 → 死循环；skipAuth 强制不带上过期令牌。

### D3：`pendingQueue` 用 Module 级变量 + 回放用 `instance(config)`

不单独再走 request 包装（避免再次解包丢 data），直接用 axios raw instance 回放；then 解包交给外层 Promise 的 resolve， 让业务层仍然 request.get 解包保持不变。

### D4：`@sca/types` 新增独立 interface `RefreshTokenDTO`

- 与后端 DTO 对齐，避免 any 类型贯穿；`auth.ts` 中 refresh 入参类型化。

### D5：单元测试 vitest 三条，**不 axios-mock-adapter 改 isRefreshing

- T1：并发 5 请求：beforeEach 设置 mock 两个 onPost 匹配；
- T2：refresh fail：onPost('/api/auth/refresh') reply(200 {code 21010}）；
- T3：被踢 code = 21008；

## 核心代码结构

## 三章两拍验收

### 三章 1：request.ts 拦截器改造
### 三章 2：auth.ts refresh 方法新增 `skipAuth + skipErrorHandler`
### 三章 3：单元测试 request.test.ts 三条

### 两拍 curl：
1. `curl -X POST http://localhost:9999/api/auth/login -d {...}` → 拿 token + refresh；
2. 等 30min（或手动 Redis `del auth:oauth2:login:*` 造 21007，`curl -X GET /api/auth/me -H "Authorization: Bearer <old>` 看刷新。
