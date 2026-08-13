## MODIFIED Requirements

### Requirement: 网关 Token 校验与透传

系统 SHALL 在网关对除白名单外的所有非预检请求校验 `Authorization: Bearer {token}` 的登录态；校验通过 SHALL 将当前用户 loginId 写入 `X-Login-Id` 头透传给下游，SHALL NOT 把原始 Token 透传给下游，**唯一例外为 auth 认证服务路径（`/api/auth/**`）**：该路径 SHALL 在透传 `X-Login-Id` 的同时保留原始 `Authorization` 头，因为 auth 是 Token 的签发与治理服务（`logout`/`kickout` 需真实 Token 定位并删除 Redis 中的会话存储）；其余所有下游服务 SHALL NOT 收到原始 Token。`OPTIONS` 预检请求 SHALL 不执行 Token 校验。

#### Scenario: 有效 Token 放行并透传

- **WHEN** 请求携带有效 Token 访问受保护接口（非 auth 服务路径）
- **THEN** 请求被转发到下游，且下游收到 `X-Login-Id` 头（值为用户 loginId），请求中不包含原始 Token

#### Scenario: auth 服务路径保留 Token

- **WHEN** 请求携带有效 Token 访问 `/api/auth/me`（或 `/api/auth/logout`、`/api/auth/me/password`）
- **THEN** 请求被转发到 auth 服务，且下游同时收到 `X-Login-Id` 头与原始 `Authorization` 头，auth 的登录态校验（`StpUtil.checkLogin()`）通过并正常返回

#### Scenario: 无效或缺失 Token 拦截

- **WHEN** 请求未携带 Token、Token 过期、被踢下线或 Token 无效（且非 OPTIONS 预检）
- **THEN** 网关返回 HTTP 401 与结构化失败响应，请求不转发到下游

#### Scenario: auth 路径携带失效 Token 由服务自身判决

- **WHEN** 请求携带过期/无效 Token 访问 `/api/auth/me`（该路径命中白名单，网关 Lenient 放行但保留 `Authorization` 头）
- **THEN** 请求被转发到 auth 服务，auth 按自身拦截器语义返回登录态失效响应（Token 过期返回 21007，未登录返回 21009），而非网关拦截 401