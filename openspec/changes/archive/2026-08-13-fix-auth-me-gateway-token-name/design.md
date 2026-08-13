## Context

现状链路（见 proposal.md - Why）：

- 前端所有请求（含登录态接口）统一经网关 8080，携带 `Authorization: Bearer {token}`。
- 网关 `SaAuthWebFilter`（`com.xytang.gateway.filter`）对白名单路径（含 `/api/auth/**`）走 Lenient 模式：Token 有效时构造透传交换，**移除 `Authorization` 头**并写入 `X-Login-Id`；Token 过期/无效时移除 `Authorization` 后游客放行。
- auth 服务（`spring-cloud-auth`）`SaTokenConfig.java` 用 `SaInterceptor` + `SaRouter.match("/**").notMatch(白名单).check(StpUtil.checkLogin())` 强制登录；`sa-token.token-name: Authorization`（Nacos `spring-cloud-auth.yaml`，配置快照 `script/sql/mysql/03-nacos-config.sql`）。
- 结果：auth 收到的请求没有 `Authorization` 头（被网关移除）→ `checkLogin` 读不到 Token → `NotLoginException`（21009）→ 401。
- 对比：system/blog 服务配置 `sa-token.token-name: X-Login-Id`，激活 common-satoken 的 `XLoginIdTrustDao`（`@ConditionalOnProperty`，从 `X-Login-Id` 头直接反查 loginId）→ 正常。

## Goals / Non-Goals

- **Goal**：仅通过网关侧一处改动，使 auth 的登录态接口（`me`/`logout`/`me/password`）经网关恢复可用；保持其他服务行为与「不透传 Token」红线不变。
- **Non-Goal**：不动 auth 服务的 token-name 与 `SaTokenConfig`、不动 `XLoginIdTrustDao`、不动前端、不动 Nacos 配置快照。

## Decisions

### D1: 网关对 `/api/auth/**` 保留 `Authorization` 头（唯一特例）

**做法**：`SaAuthWebFilter` 中新增 `isAuthServicePath(path)` 判断（`path.startsWith("/api/auth")`），在 `buildAuthedExchange`（校验通过透传）与 `stripAuthorization`（游客降级）两处：auth 路径保留 `Authorization` 头，其余路径维持现状（移除）。

**备选 1（否决）：auth 改 `sa-token.token-name: X-Login-Id`**。激活 `XLoginIdTrustDao`（继承 `SaTokenDaoDefaultImpl` 内存 DAO）后：① auth 的 `StpUtil.login()` 签发的 Token 只写入应用内存而非 Redis，网关侧用自家 Redis DAO 校验必然失败 → 登录功能直接不可用；② `AuthServiceImpl.logout()` 调用 `StpUtil.logout()` 需要真实 Token 定位并删除 Redis 存储，而请求只有 `X-Login-Id` → 注销失效、Token 残留。auth 是唯一签发 Token 的服务，与「业务服务只读登录态」的 trust-DAO 设计前提完全不同，不可复用该机制。

**备选 2（否决）：把 `/api/auth/**` 移出白名单改走强校验分支**。auth 具有大量匿名端点（`/sso/**`、`/oauth2/**`、`/register`、`/captcha`、`/enums`、`/actuator/**`），无法按前缀整体移出；且强校验分支同样会移除 `Authorization`（`buildAuthedExchange` 共用），auth 依旧 401，问题不解决。

**备选 3（采纳后否决部分）：网关对 `/api/auth` 保留 Token 同时不放行**——保留 Token 必须配合白名单 Lenient 语义：`/api/auth/me` 等登录态接口的「未登录/过期」判决语义本就属于 auth 服务（auth 全局异常精确映射 21007/21009，见 D2），网关不应在 auth 路径上叠加一次 401 判决。

**理由（为什么是 auth 而非通用规则）**：auth 是 Token 的签发/校验/撤销方（`logout()` 删除 Redis 会话存储、`kickout`/在线用户治理依赖真实 Token），是唯一「需要原始 Token 才能正确履职」的下游；其服务内部无 Token 泄露面（不向下游转发、无外部回调），因此对它的透传特例不构成安全退化。特例判定用**路径前缀**而非路由 id（避免维护白名单/路由双重声明，且 `SaAuthWebFilter` 在路由匹配前执行，拿不到 route id）。

### D2: 游客/失效 Token 场景对 auth 路径保留 `Authorization`

`stripAuthorization` 分支对 `/api/auth/**` 保留 `Authorization`：auth 拦截器读到过期 Token 时由其全局异常返回 21007（Token 过期，前端可走刷新流程），无 Token 时返回 21009——保持原有语义区分。若此处也移除，auth 只能盲答 21009，前端将丢失「过期可刷新」信号。

### D3: 规格文档同步

`openspec/specs/gateway-auth/spec.md` 的「网关 Token 校验与透传」需求增加 auth 例外（本变更 delta 已撰写，归档时 `/opsx:sync` 合入主规格），并在 `SaAuthWebFilter` 类注释与红线段落中标注该特例，防止后续维护者误删或泛化。

## Risks / Trade-offs

- [Token 透传范围扩大] → 仅限 `/api/auth/**` 一个下游；auth 无 Token 二次转发/外部暴露路径；其余全部服务行为不变（`buildAuthedExchange` 的移除逻辑保留）。
- [特例被误泛化（后续新增需要 Token 的下游时照抄）] → 注释与规格明确「唯一例外 + 理由（auth 是 Token 治理方）」；若未来出现 SSO Client 等另一 Token 消费方，应重新评估是否改用「授信服务清单」而非路径前缀（不纳入本次范围）。
- [网关 Lenient 白名单 + 保留头组合下，伪造 `X-Login-Id` 冒用] → 现状已存在（`X-Login-Id` 由网关写入），本变更不新增攻击面；auth 保留 `Authorization` 后其 `checkLogin` 以真实 Token 为准，反而比纯信任 `X-Login-Id` 更严格。

## Migration Plan

1. 改动仅一个 Java 文件（`SaAuthWebFilter.java`），编译通过后重启网关（或 IDE 热重载）即生效；auth/system/blog 无需重启（auth 无代码改动，配置不变）。
2. 回滚：`git checkout` 该文件重启网关即可，无数据/配置残留。
3. 验证清单（详见 tasks.md）：`/api/auth/me` 200、`/api/auth/logout` 200 且 Redis Token 删除、游客 `/api/auth/me` 仍 401、system/blog 接口行为不变。

## Open Questions

无（均为本变更范围内可立即落实的决策；前端 userInfo/昵称恢复属于 `me` 接口 401 修复的连带结果，无需额外设计）。