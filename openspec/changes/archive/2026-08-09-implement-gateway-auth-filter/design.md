## Context

背景见 proposal.md（Why）。现状约束：

- 网关已依赖 `sa-token-reactor-spring-boot3-starter`（1.44）+ `sa-token-redis-jackson`，Reactor 适配就绪
- 网关现有 3 个路由级 filter（TraceId/Log/Path），无鉴权、无 `X-Login-Id` 透传
- common-satoken 的设计是「网关鉴权、业务服务读 `X-Login-Id` 不校验 Token」，但还原过滤器未实现
- 业务服务均已用 `@SaCheckRole`/`@SaCheckPermission` 标注（含 server-monitor 新增接口），因无登录态而全部不生效
- 前端 axios 已统一携带 `Authorization` 头；`/ws/**` 走 WebSocket
- 跨端契约：登录态失效业务码在 `BizCode`（如 `AUTH_NOT_LOGIN` 等），HTTP 401/403 语义已定

## Goals / Non-Goals

**Goals:**

- 网关统一校验 Token，未登录/失效请求返回 401 结构化响应
- 校验通过透传 `X-Login-Id`（不透传原始 Token），白名单匿名放行且可配置
- common-satoken 从 `X-Login-Id` 还原登录态，使全项目 `@SaCheckRole`/`@SaCheckPermission` 生效

**Non-Goals:**

- 不改造 auth 登录/SSO/OAuth2 流程
- 不做按钮级细粒度权限（权限点由 stp-permission 定义）
- 不实现路由级 `SaTokenGatewayFilterFactory`（采用全局 SaReactorFilter）
- 不处理 WebSocket 消息级鉴权（仅握手鉴权）

## Decisions

### 网关鉴权：自定义 SaAuthWebFilter（全局）

```
请求 → SaAuthWebFilter（gateway，全局 WebFilter）
  ├ 命中白名单（gateway.security.ignore-paths）→ 直接放行
  ├ 未命中 → SaReactorSyncHolder.setContext 后 StpUtil.checkLogin()（Mono.fromCallable + boundedElastic）
  │    ├ 通过 → mutate exchange：透传 X-Login-Id 头 + 移除 Authorization 头 → 转发
  │    ├ 失败/过期 → onErrorResume(NotLoginException) → 401 + R<Void> JSON
  │    └ 其他异常 → 500 + R<SYS_ERROR>
  └ 转发到下游服务
```

- **选择**：自定义 `SaAuthWebFilter`（`WebFilter` + `Ordered.HIGHEST_PRECEDENCE`），白名单用 `AntPathMatcher` 匹配 `ignorePaths`，校验用 `Mono.fromCallable(() -> SaReactorSyncHolder.setContext(exchange, ...))` 调度到 `boundedElastic` 避免阻塞事件循环。
- **放弃 SaReactorFilter 的原因**（实现验证发现）：其 `setError` 返回值经 `String.valueOf` 后以 `text/plain` + 200 写入响应，无法满足 401 + `R<Void>` JSON 语义。
- **替代A**：路由级 `SaTokenGatewayFilterFactory`——需每路由显式声明，漏配即未鉴权，放弃。
- **透传安全**：校验通过后 `mutate().header(X-Login-Id, loginId).headers(remove(Authorization))`，确保原始 Token 不泄露到下游（对齐跨端契约红线）。

### 白名单配置：Nacos

- **选择**：`gateway.security.ignore-paths` 放 Nacos `spring-cloud-gateway.yaml`（经 existing config 注入），代码用 `@ConfigurationProperties` 绑定，`SaReactorFilter.addExclude` 动态读取。
- **清单**：
  - `/api/auth/**`（登录/验证码/注册/SSO/OAuth2 公开端点）
  - 公开浏览：`/api/articles`（列表）、`/api/articles/*`（详情）、`/api/comments/**` 评论列表、`/api/system/public/**`
  - `/actuator/health`
  - `/doc.html`、`/v3/api-docs/**`、`/webjars/**`（文档）
- **替代**：硬编码在 application.yml —— 不可动态调整，放弃。

### 401/403 响应：结构化 R<Void>

- **选择**：网关 `setError` 捕获 `NotLoginException` 等，返回 HTTP 401 + `R<Void>`（code=登录态失效码、message 友好提示）；下游权限不足由 `GlobalExceptionHandler` 返回 403 + `R<Void>`。
- **替代**：返回纯文本/网关自有 JSON —— 与全项目 `R<T>` 契约不符，放弃。

### 下游登录态还原：common-satoken `X-Login-Id` 还原

```
业务服务（Servlet）→ SaTokenContextFilter（common-satoken）
  ├ 读取 X-Login-Id 头
  ├ 覆写 Sa-Token 上下文：token 来源 = X-Login-Id，且直接信任该值为 loginId
  │   （网关已校验，下游不再校验 Token —— 符合 common-satoken 设计）
  └ StpUtil.getLoginId() 返回 X-Login-Id → @SaCheckRole/@SaCheckPermission 生效
```

- **选择**：common-satoken 提供 `XLoginIdTrustDao`（条件 `sa-token.token-name=X-Login-Id` 激活，`@Primary` 覆盖默认 Redis DAO）+ `SaTokenMvcConfig` 注册 `SaInterceptor`。业务服务配置 `sa-token.token-name: X-Login-Id` 且 **`token-prefix` 置空**（否则 X-Login-Id 值无 Bearer 前缀会被 Sa-Token 识别为 token 缺失）。`StpUtil.getLoginId()` 经信任 dao 返回 X-Login-Id，复用 `StpInterfaceImpl` 完成 RBAC。
- **实现要点**：`XLoginIdTrustDao.get(key)` 覆写——key 含 `:token:` 且请求带 X-Login-Id 头时直接返回该值（网关已校验，信任）；`@Primary` 解决与 `SaTokenDaoForRedisTemplate` 的多 bean 冲突。
- **替代A**：业务服务各自实现 —— 重复且违反公共能力下沉，放弃。
- **替代B**：`StpUtil.login(loginId)` 还原 —— 会创建新 Token/Session，语义错误，放弃。

### WebSocket 握手鉴权

- **选择**：`/ws/**` 纳入 SaReactorFilter 鉴权，Token 从 query 参数 `token` 读取（浏览器 WebSocket 无法自定义 Header，前端 `useWebSocket` 已约定 URL 拼接）；SaReactorFilter 校验通过后透传 `X-Login-Id` 到 WebSocket 握手下游。
- **风险**：WebSocket 请求路径匹配 `/**`，需在 `setAuth` 中对 `/ws/**` 走 query token 读取分支。

## Risks / Trade-offs

- [透传 X-Login-Id 依赖 SaReactorFilter 内部 exchange 传播] → 若 auth 回调 mutate 不生效，改用「attribute + 独立 LoginIdHeaderFilter」方案，职责分离更稳
- [白名单配置不当导致登录接口被拦截形成死锁] → 白名单默认包含全部 `/api/auth/**` 与公开浏览路径，启动前用 curl 冒烟验证登录链
- [下游还原依赖 Sa-Token 1.44 上下文覆写 API] → 若 `getModelBox()` 覆写不适用，退化为自定义 `SaTokenDao`（信任 X-Login-Id）+ 覆写 token 来源，tasks 中标注验证点
- [全项目接口开始鉴权可能影响既有未带 Token 调用] → 前端 axios 已统一带 Token；端到端验证时重点回归登录/公开浏览/文档
- [WebSocket 握手走 query token 有泄露风险] → 生产建议改用短时效握手参数或 WSS，dev 环境可接受

## Migration Plan

1. 网关：新增 `SaReactorFilter` 配置类 + `IgnorePathsProperties`（读 Nacos）+ 401 响应处理；Nacos `spring-cloud-gateway.yaml` 增加 `gateway.security.ignore-paths`
2. common-satoken：新增 `LoginIdContextFilter` 与 Sa-Token 上下文适配（`AutoConfiguration.imports` 声明）
3. 验证：未登录访问受保护接口 → 401；登录后访问 → 放行且下游 `@SaCheckRole` 生效（403 越权）；白名单路径匿名可达；WebSocket 握手带 token 可达
4. 回滚：移除 SaReactorFilter bean 与 common-satoken filter，恢复现状（无鉴权）

## Open Questions

- 无（关键分叉已与用户确认：全局 SaReactorFilter + 完整闭环含下游还原）