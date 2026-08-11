# Change E Proposal: fix-p0-frontend-token-refresh

## 1. Why

- 后端 `C-P1-03` 已于 `ae4c9b6` 完整交付 `POST /api/auth/refresh`（一次性消费 + rotate + logout/kickout/改密码反向映射清理），B-P0-03 的依赖矩阵（spec.md 附录 C）已解锁：checklist B-P0-03 行 `⚠️ Blocked by C-P1-03` → `⏳ 待处理`。
- 当前 `@sca/api` 包 [request.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/packages/api/src/request.ts#L58-L101) 的响应拦截器只要命中 `LOGIN_REQUIRED_CODES`（含 21007 Token 过期、29001 网关 Token 缺失）或 HTTP 401 兜底就立即 `clearToken() + redirectToLogin()`，用户 30min 后**必须重登录**，半填的文章/草稿、Pinia 状态、滚动位置、SPA 路由 state 全丢，流失率极高。
- 无并发合并：Dashboard 进入时会并发拉取 5 个接口（me/menus/stats/articles/messages），若 5 个请求同时在 30min 节点全部 401，当前实现会触发 5 次跳转登录、5 次 clearToken，存在竞态且性能浪费。
- 本问题为 P0（影响全量登录用户），D4-5 里程碑（spec.md）强制要求「登录会话无感刷新 + 缓存降级」，缺失本 Change D4-5 无法闭环。
- 安全影响：当前 refreshToken 已随 LoginVO 下发（存储于 `@sca/utils` 的 `refresh_token` localStorage 键），**放而不用等同于暴露 7d 静态令牌**，未实现 rotate 等于浪费 C-P1-03 的安全交付。

## 2. What Changes

### 前端链路（@sca/api + @sca/types + @sca/utils，零新增 npm 包）

1. **`@sca/types` 新增 `RefreshTokenDTO` 接口**（1 字段 `refreshToken: string`，min=32 max=128，对齐后端 DTO）。
2. **`@sca/api` 新增 `auth.ts` 服务方法 `refresh(dto: RefreshTokenDTO): Promise<LoginVO>`**：
   - URL = `POST /api/auth/refresh`，**强制** `{ skipErrorHandler: true, skipAuth: true }`：跳统一错误拦截（否则 refresh 失败又命中 LOGIN_REQUIRED_CODES → 无限递归 redirect），跳 Auth（refresh 接口白名单/匿名访问、无需带 Authorization Bearer）。
3. **`request.ts` 响应拦截器**核心改造（仅 `error` 分支，`onFulfilled` 业务 code 不动）：
   - 新增 3 个模块级状态变量 + 1 个队列类型：
     - `isRefreshing = false`（并发合并锁：同一进程同一时刻最多发起 1 次 refresh）
     - `refreshPromise: Promise<any> | null = null`（刷新 Promise，供排队请求 `.then`）
     - `pendingQueue: Array<{ resolve: (newToken: string) => void; reject: (err: any) => void; config: InternalAxiosRequestConfig }>`（失败时统一 reject；成功时 resolve 并回放）
   - 触发刷新条件（**必须同时满足 3 条，缺一不进入 refresh**）：
     ① `status === 401` **或** `r.code ∈ LOGIN_REQUIRED_CODES` 且 code **不是** `21010 / 21005 / 21006 / 21008`（= refresh 自身失败/禁用/锁定/踢下线 → 这些状态不具备可刷新性）
     ② `!config.skipAuth`（登录/注册/refresh 等匿名接口 skipAuth，命中 401 直接跳登录，不回刷）
     ③ `@sca/utils.getRefreshToken()` 非空串（无 refreshToken 时直接跳登录，队列没意义）
   - 刷新流程：
     - 若 `!isRefreshing` → `isRefreshing = true`，调 `authApi.refresh({ refreshToken: getRefreshToken() })`，生成 Promise 挂到 `refreshPromise`；
       - **成功**：写回 `setToken( Bearer ${tokenValue} )` + `setRefreshToken(newRefreshToken ?? '')` → 遍历 `pendingQueue`，逐条回放 `instance({ ...config, headers: { ...config.headers, Authorization: newToken } })` resolve；清空队列；`isRefreshing=false`。
       - **失败**：`clearToken()` → 遍历队列统一 reject err → **通过 `redirectFn` / fallback** 调 `redirectToLogin()` 仅 1 次；清空队列；`isRefreshing=false`。
     - 若 `isRefreshing === true` → 不发起新 refresh，把「重放 config」push 进 `pendingQueue`，返回 `refreshPromise.then(() => instance({ ...config, headers: { ...config.headers, Authorization: getToken() } }))`。
   - **不满足刷新条件的 401 / LOGIN_REQUIRED**：保留原有 `clearToken() + redirectToLogin()`（如被踢、禁用、锁、refresh 失败）。
4. **复用 B-P0-05 回调架构**：刷新失败跳登录走 `registerRedirectHandler` 注入的 router.push，**绝不** 在 `@sca/api` 包直接 `import router from 'vue-router'`（OpenSpec 前端红线：包边界不可引用 router）。
5. **单元测试**（[request.test.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/packages/api/src/__tests__/request.test.ts) 追加 3 条用例，**不新增测试依赖**）：
   - T1：并发 5 请求同时 401 → 只触发 1 次 `/api/auth/refresh`，5 请求最终全部 resolve；
   - T2：refresh 失败（返回 21010 refreshToken invalid）→ 5 请求全部 reject，`clearToken()` 仅调用 1 次，`redirectFn('/login?...')` 仅调用 1 次；
   - T3：用户被踢/禁用（code 21005 / 21008）**不进入刷新**，直接 `clearToken() + redirectToLogin()`。

## 3. Capabilities

- **无感刷新**：Sa-Token 30min 会话过期后，用户侧 0 操作，Dashboard / 文章管理 / 任何带 Token 的接口均能回放成功，无需打断操作；同一 refresh 周期并发请求合并为 1 次（服务端减轻压力 + 前端无竞态）。
- **边界安全**：被踢、禁用、锁定、refresh 自身失败 4 类不可恢复错误**绝不**调用 refresh，避免死循环；登录/注册/refresh 接口 `skipAuth` 主动跳过刷新判断。
- **回调架构**：跳转与消息提示全部由应用层 `registerRedirectHandler` / `registerMessageHandler` 注入，`@sca/api` 零耦合 vue-router / naive-ui（B-P0-05 + OpenSpec 前端红线）。
- **零新增依赖**：全部复用 axios 拦截器 + @sca/utils 既有 `getRefreshToken`/`setRefreshToken` 方法，符合 OpenSpec 前端 3 条红线第一条「禁止引入任何新增 npm 包」。

## 4. Impact

- **打包**：`@sca/utils` 无变动，`@sca/types` 仅 1 个 interface，`@sca/api` 仅 request.ts 重写 error 分支 + auth.ts 加 1 方法；包大小无明显增长。
- **兼容**：现有业务层 `request.get/post/put/delete` 调用签名不变、返回解包 `data` 不变；B-P0-05 的 `registerRedirectHandler` 回调复用不变。
- **部署**：只更新前端包，不需要后端或网关变动（C-P1-03 的 `/auth/refresh` 白名单已在网关 `/auth/**` 覆盖）。
- **性能**：Dashboard 5 并发过期场景 → 服务端 refresh 调用从 N 次降为 1 次，网关层返回 401 后前端平均耗时 ≤ 100ms（内网）。

## 5. Non-Goals

1. ❌ **主动提前刷新**（过期前 2~5min 主动调 `/auth/refresh`）：MVP 阶段不做，仍采用「被动 401 触发」，复杂度更低且足够满足 95% 用户；后续 P2 迭代可在 `store/user.ts` 中加 `expireAt` 加 setTimeout。
2. ❌ **WebSocket / SSE 的实时链路 Token 刷新**：B-P1-07 WebSocket Token 独立 Change 承接，本 Change 只处理 axios HTTP。
3. ❌ **持久化 pendingQueue 到 sessionStorage**：浏览器刷新或整页跳过时队列丢失属合理预期（此时用户需重登录，无状态保留），不引入额外持久化。
4. ❌ **jti / 刷新令牌撤销黑名单**：后端反向映射 Set 已在 logout/改密/踢人时批量销毁 refresh，本层不做 jti。
5. ❌ **重试 N 次**：MVP 只刷新 1 次，失败直接跳登录（避免刷新失败循环刷屏）；可重试留给 P2 加拦截器 `retryAfterRefresh` 计数器。
