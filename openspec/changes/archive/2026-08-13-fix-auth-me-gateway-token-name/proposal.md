## Why

经网关调用 auth 服务的登录态接口（`GET /api/auth/me`、`POST /api/auth/logout`、`PATCH /api/auth/me/password`）全部返回 401（21009 未登录）。根因：网关 `SaAuthWebFilter` 校验 Token 后移除 `Authorization` 头（防泄露红线，仅透传 `X-Login-Id`），而 auth 服务 `sa-token.token-name: Authorization`（Nacos `spring-cloud-auth.yaml`），其 `SaTokenConfig` 拦截器 `StpUtil.checkLogin()` 从 `Authorization` 头读不到 Token → 未登录 401。连带表现：前端刷新页面后 `getMe` 失败 → Pinia 中 userInfo 缺失 → 顶栏昵称/头像不显示、发表评论时昵称为空。

## What Changes

- 网关 `SaAuthWebFilter` 增加唯一特例：路径以 `/api/auth` 开头时，鉴权通过后**保留 `Authorization` 头**透传给下游（auth 是令牌颁发与治理服务，`logout()` 需真实 Token 删除 Redis 存储），`X-Login-Id` 照常透传。
- 游客降级分支（`stripAuthorization`）对 `/api/auth/**` 同样保留 `Authorization`，使 auth 能区分「Token 过期」（21007）与「未登录」（21009）。
- **不改** auth 服务的 `sa-token.token-name`（保持 `Authorization`）、**不改** auth 与网关注册表、**不改**前端（userInfo/昵称随 `me` 接口恢复自动修复）。
- 同步收敛该特例的文档注释与 `gateway-auth` 规格：`SHALL NOT 把原始 Token 透传给下游` 增加 auth 服务例外说明（附理由：唯一需要真实 Token 的下游，其内部无 Token 泄露面）。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `gateway-auth`: 「网关 Token 校验与透传」需求中「禁止透传原始 Token」增加 auth 服务例外 —— 网关对 `/api/auth/**` 保留 `Authorization` 头透传，其余服务维持不透传。

## Non-goals

- 不把 auth 服务的 `token-name` 改为 `X-Login-Id`（不可行且有害：激活 `XLoginIdTrustDao` 后登录签发的 Token 只存 auth 应用内存而非 Redis，网关侧 Redis 校验必然失败 → 登录功能直接不可用；且 `logout()` 拿不到真实 Token 无法删除 Redis 存储）。
- 不把 `/api/auth/**` 移出网关白名单改走强校验（auth 具有大量匿名端点如 `/sso/**`、`/oauth2/**`、`/register`，需保持白名单；登录态由 auth 自身拦截器兜底）。
- 不处理 `spring-cloud-system#UserController` 缺少 `@SaCheck*` 的既有问题（另案跟踪，见 memory auth-gateway-issues）。
- 不调整前端评论面板昵称渲染逻辑（根因在后端 `me` 接口 401，恢复后自动修复）。

## Impact

- 后端代码：`spring-cloud-alibaba/spring-cloud-gateway/src/main/java/com/xytang/gateway/filter/SaAuthWebFilter.java`（唯一改动文件，约 3 处分支逻辑 + 注释）。
- 规格文档：`openspec/specs/gateway-auth/spec.md`（变更内 delta，归档时同步）。
- 依赖/系统：无新增依赖、无配置变更（`03-nacos-config.sql` 无需改动）、无前端改动。
- 风险：Token 透传范围仅限 auth 服务；auth 服务本身即 Token 的签发/校验/撤销方，不存在新的泄露面。其余服务行为完全不变。