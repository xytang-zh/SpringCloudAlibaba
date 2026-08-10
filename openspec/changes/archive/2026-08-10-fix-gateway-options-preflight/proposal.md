## Why

网关 `SaAuthWebFilter` 以最高优先级（`Ordered.HIGHEST_PRECEDENCE`）对所有请求强制校验 Token，但未区分 HTTP 方法。浏览器跨域请求的 `OPTIONS` 预检请求（CORS Preflight）不携带 `Authorization` 头，一旦路径不在白名单即被返回 401，真实业务请求无法发出。开发环境因 Vite 同源代理（`server.proxy`）未触发跨域而掩盖了该问题；生产环境前端跨域直连网关时，所有受保护接口的预检将被拦截，导致整站登录态相关功能不可用。

## What Changes

- 在 `SaAuthWebFilter.filter()` 入口新增 HTTP 方法判断：`OPTIONS` 请求直接放行到过滤器链，不执行 Token 校验，交由 `CorsWebFilter` 处理 CORS 响应头。
- 保持 `CorsConfig`（白名单、`Access-Control-Allow-Origin` 显式白名单、`allowCredentials`、`maxAge`）不变，预检响应头由既有 `CorsWebFilter` 承担。
- 新增网关测试用例：`OPTIONS` 预检请求返回 HTTP 200 且不要求 Token、不进入下游鉴权拦截。

## Non-goals

- 不调整 `SaAuthWebFilter` 的过滤器顺序（保留 `Ordered.HIGHEST_PRECEDENCE`，维持"鉴权必须最先执行"的安全不变量）。
- 不修改 `CorsConfig` 的白名单与 CORS 响应策略。
- 不处理 Dubbo QoS 端口 22222 冲突告警（另一环境既有问题，需另开变更）。
- 不改动鉴权白名单路径集合（`gateway.security.ignore-paths`）。

## Capabilities

### New Capabilities

- 无

### Modified Capabilities

- `gateway-auth`: 在"网关 Token 校验与透传"需求中补充规则——`OPTIONS` 预检请求不校验 Token、直接放行，由 CORS 过滤器返回响应头。

## Impact

- **受影响代码**：
  - `spring-cloud-alibaba/spring-cloud-gateway/src/main/java/com/xytang/gateway/filter/SaAuthWebFilter.java`（新增 OPTIONS 放行分支）
  - `spring-cloud-alibaba/spring-cloud-gateway/src/test/java/com/xytang/gateway/`（新增/扩展 WebTestClient 测试）
- **受影响配置**：无（`application.yml` 白名单与 Nacos `spring-cloud-gateway.yaml` 均不改动）。
- **受影响系统**：网关（8080）鉴权链路；前端生产环境跨域直连网关场景为该问题的主要受益方。