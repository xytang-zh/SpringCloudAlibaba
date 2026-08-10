## Why

项目设计的鉴权链路是「网关统一校验 Token → 透传 `X-Login-Id` → 下游还原登录态」，但网关的 Sa-Token 鉴权过滤器和 common-satoken 的 `X-Login-Id` 还原过滤器均未实现，导致全项目接口**无鉴权**：实测未带 Token 也能访问受保护接口（如服务器监控），`@SaCheckRole` / `@SaCheckPermission` 注解普遍不生效。本次补齐鉴权闭环，让 RBAC（stp-permission）真正落地。

## What Changes

- **网关新增全局鉴权过滤器（SaReactorFilter）**：
  - 校验所有请求的 `Authorization: Bearer {token}`（Sa-Token 1.44 Reactor API）
  - 校验通过：解析 loginId 并透传 `X-Login-Id` 头到下游（**禁止**透传原始 Token）
  - 校验失败：返回 HTTP 401 + `R<Void>` JSON（登录态失效语义）
  - 白名单路径匿名放行，白名单集中配置于 Nacos `gateway.security.ignore-paths`
- **common-satoken 新增 `X-Login-Id` 还原**：业务服务通过过滤器从 `X-Login-Id` 头还原登录态到 Sa-Token 上下文，使 `StpUtil.getLoginId()` 可用、`@SaCheckRole` / `@SaCheckPermission` 生效（配合既有 stp-permission 的 StpInterface 权限查询）
- **白名单清单**：登录/验证码/注册、公开浏览接口（文章列表/详情/评论列表）、`/actuator/health`、`/doc.html`、`/v3/api-docs` 等
- **BREAKING**：修复后全项目受保护接口开始鉴权，未带有效 Token 的请求将返回 401（此前裸奔可访问）

## Capabilities

### New Capabilities

- `gateway-auth`: 网关统一鉴权能力面，覆盖 Token 校验、白名单放行、`X-Login-Id` 透传、下游登录态还原，支撑 `@SaCheckRole`/`@SaCheckPermission` 生效

### Modified Capabilities

- 无（`stp-permission` 的权限查询需求不变，本 change 是其前置前置登录态还原）

## Impact

- **网关** `spring-cloud-alibaba/spring-cloud-gateway/`：新增 `SaReactorFilter` 配置、白名单读取、401 响应处理；Nacos `spring-cloud-gateway.yaml` 新增 `gateway.security.ignore-paths`
- **公共模块** `spring-cloud-common/spring-cloud-common-satoken/`：新增 `X-Login-Id` 还原过滤器与上下文适配
- **全业务服务**（auth/system/article/comment）：行为变化——`@SaCheckRole`/`@SaCheckPermission` 开始生效，未登录请求被拦截
- **网关依赖**：`sa-token-reactor-spring-boot3-starter` 已存在，无需新增
- **前端**：现有 axios 已带 Authorization 头，原则上无需改动；若存在未带 Token 调用的公共接口需核对白名单

## Non-goals

- 不改造 SSO/OAuth2 登录流程（auth 服务不变）
- 不做按钮级细粒度权限（权限点已由 stp-permission 定义）
- 不实现路由级 `SaTokenGatewayFilterFactory`（采用全局 SaReactorFilter）
- 不处理文件上传/下载等特殊鉴权（文件接口走统一鉴权）