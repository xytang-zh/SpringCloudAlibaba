## Purpose

定义网关统一鉴权与下游登录态还原：网关校验 Token 并提供匿名白名单，校验通过透传 `X-Login-Id`，下游据此还原登录态，使 RBAC 权限校验（`@SaCheckRole`/`@SaCheckPermission`）真正生效。

## Requirements

### Requirement: 网关 Token 校验与透传

系统 SHALL 在网关对除白名单外的所有非预检请求校验 `Authorization: Bearer {token}` 的登录态；校验通过 SHALL 将当前用户 loginId 写入 `X-Login-Id` 头透传给下游，SHALL NOT 把原始 Token 透传给下游，**唯一例外为 auth 认证服务路径（`/api/auth/**`）**：该路径 SHALL 在透传 `X-Login-Id` 的同时保留原始 `Authorization` 头，因为 auth 是 Token 的签发与治理服务（`logout`/`kickout` 需真实 Token 定位并删除 Redis 中的会话存储）；其余所有下游服务 SHALL NOT 收到原始 Token。`OPTIONS` 预检请求 SHALL 不执行 Token 校验。

#### Scenario: 有效 Token 放行并透传

- **WHEN** 请求携带有效 Token 访问受保护接口（非 auth 服务路径）
- **THEN** 请求被转发到下游，且下游收到 `X-Login-Id` 头（值为用户 loginId），请求中不包含原始 Token

#### Scenario: auth 服务路径保留 Token

- **WHEN** 请求携带有效 Token 访问 `/api/auth/me`（或 `/api/auth/logout`、`/api/auth/me/password`）
- **THEN** 请求被转发到 auth 服务，且下游同时收到 `X-Login-Id` 头与原始 `Authorization` 头，auth 的登录态校验（`StpUtil.checkLogin()`）通过并正常返回

#### Scenario: auth 路径携带失效 Token 由服务自身判决

- **WHEN** 请求携带过期/无效 Token 访问 `/api/auth/me`（该路径命中白名单，网关 Lenient 放行但保留 `Authorization` 头）
- **THEN** 请求被转发到 auth 服务，auth 按自身拦截器语义返回登录态失效响应（Token 过期返回 21007，未登录返回 21009），而非网关拦截 401

#### Scenario: 无效或缺失 Token 拦截

- **WHEN** 请求未携带 Token、Token 过期、被踢下线或 Token 无效（且非 OPTIONS 预检）
- **THEN** 网关返回 HTTP 401 与结构化失败响应，请求不转发到下游

### Requirement: 白名单匿名放行

系统 SHALL 提供可配置的匿名白名单路径（登录、验证码、注册、公开浏览、健康检查、接口文档等）；命中白名单的请求 SHALL 不校验 Token 直接放行；白名单集中配置且变更后即时生效。

#### Scenario: 白名单路径免登录

- **WHEN** 请求路径命中白名单（如登录、验证码、公开文章列表）
- **THEN** 请求直接放行到下游，不要求携带 Token

#### Scenario: 白名单配置变更生效

- **WHEN** 管理员在配置中心修改白名单路径
- **THEN** 变更即时生效，新路径按新规则放行或拦截

### Requirement: 下游登录态还原

业务服务 SHALL 从网关透传的 `X-Login-Id` 头还原登录态，使 Sa-Token 的 `StpUtil.getLoginId()` 返回该 loginId，`@SaCheckRole`/`@SaCheckPermission` 按既有 RBAC 链路（StpInterface 查询角色权限 + Redis 缓存）执行校验。

#### Scenario: 角色校验生效

- **WHEN** 已登录用户调用标注 `@SaCheckRole("ADMIN")` 的接口
- **THEN** 服务端按该用户真实角色校验，有权限则放行，越权则返回 HTTP 403

#### Scenario: 无 X-Login-Id 视为未登录

- **WHEN** 请求未携带 `X-Login-Id` 头（如匿名请求直接调用受保护接口）
- **THEN** 服务端视为未登录，`@SaCheckRole` 校验不通过并返回登录态失效响应

### Requirement: 鉴权失败响应格式

网关鉴权失败 SHALL 返回结构化失败响应（`code` 为登录态失效业务码，`message` 为用户友好提示），HTTP 状态码为 401；业务服务权限校验失败返回 HTTP 403。

#### Scenario: 未登录访问返回 401

- **WHEN** 未登录请求访问受保护接口被网关拦截
- **THEN** 返回 HTTP 401，body 为统一响应结构（登录态失效码 + 友好提示）

#### Scenario: 越权访问返回 403

- **WHEN** 已登录但角色不足的用户调用高权限接口
- **THEN** 返回 HTTP 403，body 为统一响应结构（无权限提示）

### Requirement: OPTIONS 预检请求放行

网关 SHALL 对 `OPTIONS` 预检请求直接放行，不校验 Token、不要求登录态；预检响应头由 CORS 过滤器（`CorsWebFilter`）提供，网关 SHALL 返回 HTTP 200 与 CORS 响应头。

#### Scenario: 跨域预检请求放行

- **WHEN** 浏览器发起 `OPTIONS` 预检请求（携带 `Origin` 与 `Access-Control-Request-Method` 头）访问受保护接口
- **THEN** 网关返回 HTTP 200，响应包含 CORS 白名单相关响应头，不要求携带 Token，请求不进入下游业务路由

#### Scenario: 预检请求不触发鉴权拦截

- **WHEN** `OPTIONS` 预检请求针对非白名单路径（如 `/api/system/users`）
- **THEN** 网关不返回 401，直接放行预检，由 CORS 过滤器生成响应头