## MODIFIED Requirements

### Requirement: 网关 Token 校验与透传

系统 SHALL 在网关对除白名单外的所有非预检请求校验 `Authorization: Bearer {token}` 的登录态；校验通过 SHALL 将当前用户 loginId 写入 `X-Login-Id` 头透传给下游，SHALL NOT 把原始 Token 透传给下游。`OPTIONS` 预检请求 SHALL 不执行 Token 校验。

#### Scenario: 有效 Token 放行并透传

- **WHEN** 请求携带有效 Token 访问受保护接口
- **THEN** 请求被转发到下游，且下游收到 `X-Login-Id` 头（值为用户 loginId），请求中不包含原始 Token

#### Scenario: 无效或缺失 Token 拦截

- **WHEN** 请求未携带 Token、Token 过期、被踢下线或 Token 无效（且非 OPTIONS 预检）
- **THEN** 网关返回 HTTP 401 与结构化失败响应，请求不转发到下游

## ADDED Requirements

### Requirement: OPTIONS 预检请求放行

网关 SHALL 对 `OPTIONS` 预检请求直接放行，不校验 Token、不要求登录态；预检响应头由 CORS 过滤器（`CorsWebFilter`）提供，网关 SHALL 返回 HTTP 200 与 CORS 响应头。

#### Scenario: 跨域预检请求放行

- **WHEN** 浏览器发起 `OPTIONS` 预检请求（携带 `Origin` 与 `Access-Control-Request-Method` 头）访问受保护接口
- **THEN** 网关返回 HTTP 200，响应包含 CORS 白名单相关响应头，不要求携带 Token，请求不进入下游业务路由

#### Scenario: 预检请求不触发鉴权拦截

- **WHEN** `OPTIONS` 预检请求针对非白名单路径（如 `/api/system/users`）
- **THEN** 网关不返回 401，直接放行预检，由 CORS 过滤器生成响应头