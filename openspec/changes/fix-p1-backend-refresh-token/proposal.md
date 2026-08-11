# Change D Proposal: fix-p1-backend-refresh-token

## 1. Why

- 登录接口 `POST /login` 已生成 `refreshToken`（64 位随机串，Redis `auth:oauth2:refresh:` 前缀，TTL=7d）返回前端，但**无任何消费端点**。
- 访问令牌 Sa-Token 会话默认 `LOGIN_TOKEN_TIMEOUT_SECONDS=1800s`（30min），过期后前端 B-P0-02 拦截器会直接 `redirectToLogin`，用户半填表单/滚动位置/Pinia 状态全丢。
- 交叉依赖矩阵（spec.md §附录 C）明确：`B-P0-03（前端刷新队列） Blocked by C-P1-03（后端 RefreshToken 接口）`，不交付本 Change 则 D4-5 整体 Token 与缓存里程碑（spec.md 表 D4-5）无法闭环。
- 安全缺陷：当前 logout 仅清 Sa-Token 会话（`StpUtil.logout()`），**refreshToken 仍在 Redis 中可被重放**至 7d 过期，存在会话劫持风险窗口。

## 2. What Changes

### 后端链路（Spring Cloud Auth 单模块）

1. **新增 DTO `RefreshTokenDTO`**：单字段 `refreshToken(String)`，带 `@NotBlank`。
2. **AuthService 接口新增 `refreshToken()`**：
   - 入参：`refreshToken`、`ip`、`userAgent`
   - 返回：`LoginVO`（与 login 完全对齐，含新 tokenName/tokenValue/expiresIn/refreshToken）
3. **AuthServiceImpl 实现**：
   - `getAndDelete(REFRESH_TOKEN_PREFIX + token)`（Redis 原子一次性消费，防重放）
   - userId 空 → `throw new AuthException(BizCode.AUTH_REFRESH_TOKEN_INVALID)`（需确认 BizCode 已存在或复用 AUTH_TOKEN_EXPIRED）
   - 查 `AuthUser` 校验状态 `NORMAL`
   - 查 `roleCodes`，再次调用 `doLogin()` 签发新会话 + 生成**新** refreshToken（rotate 策略，旧 token 已被 getAndDelete 销毁）
   - 维护**反向映射 Set**：`auth:oauth2:user_refresh:{userId}`，login/register/refresh 时 sadd，logout/kickout/修改密码时批量取 Set 成员全部 delete
4. **AuthController 新增 `POST /auth/refresh`**：body `RefreshTokenDTO`，无登录态要求（@AnonymousAccess 或网关白名单放行），返回 `R<LoginVO>`，OperationLog 打 `AUTH_REFRESH`。
5. **AuthConstants 新增反向映射前缀**：`USER_REFRESH_TOKENS_PREFIX = "auth:oauth2:user_refresh:"`
6. **logout 改造**：除 `StpUtil.logout()` 外，再从反向映射 Set 取全部 refreshToken key 批量 delete（一次性清 Redis 中用户所有 refreshToken，彻底断会话）
7. **updatePassword 改造**：已有 `StpUtil.logout()`，追加同 logout 的反向映射批量清。
8. **kickout 改造**：对指定 userId 执行反向映射批量清 refreshToken（当前 kickout 只 StpUtil.logout(userId)，需对齐）。

### 前端（本 Change 不落地，仅解除 checklist 中 B-P0-03 的 Blocked 状态为 ⏳ 待处理）

- B-P0-03 移至后续 Change E 承接（前端 axios 响应 401 队列 + 并发 race 合并刷新）。
- 但网关白名单（如有 `/auth/**` 放行）确认 `/auth/refresh` 已覆盖，无需额外白名单配置。

## 3. Capabilities

- **会话无感刷新**：前端 accessToken 30min 过期前 2min 调 refresh，返回新 accessToken + 新 refreshToken，用户无感知。
- **一次性消费 + rotate**：refreshToken 用 Redis Lua 等价 opsForValue().getAndDelete()（Spring Data Redis 2.6+ 支持），严格防重放；每次刷新必得新 token，符合 OAuth2 Security Best Current Practice。
- **会话彻底销毁**：logout / 修改密码 / 踢人下线 三种场景**均清全部 refreshToken**，消除原 7d 劫持风险窗口。

## 4. Impact

- **部署影响**：auth 服务单模块更新，重启后生效，Redis 中存量 `auth:oauth2:refresh:*` 兼容（格式未变）；反向映射 Set 启动后动态增量构建，老用户首次 refresh 未入 Set 也能工作（缺 Set 时 fallback 单条清当前 token）。
- **兼容性**：login/register/logout/me/password/kickout 接口请求响应**零变化**，纯新增端点 + 内部安全加固，向后 100% 兼容。
- **性能**：refresh 约 2~3 Redis 命令（hDel + sMembers + del 批量），1 次 AuthUser 主键查，<30ms 内完成，无性能风险。
- **合规**：对齐《网络安全等级保护 2.0》第三级"会话注销后残留信息应被清除"要求（原本 refreshToken 残留，现 logout 彻底清）。

## 5. Non-Goals

1. ❌ **B-P0-03 前端 Token 刷新队列**：不在本 Change 范围，交由后续 Change E（checklist 解除 ⚠️ Blocked → ⏳ 待处理）。
2. ❌ **Refresh Token 持久化到 MySQL**：仍用 Redis（会话级数据本就应放内存，7d TTL 与 REMEMBER_ME 对齐）；不引入 DB。
3. ❌ **Refresh Token 设备绑定、IP 绑定、UA 绑定风控**：US3 再补（当前 login 风控的 LoginRiskService 未接入 refresh）。
4. ❌ **OAuth2 Authorization Code / OIDC 标准流**：继续走 MVP 的自有 refresh 端点，不引入 Spring Authorization Server 全家桶（避免引入新增依赖，OpenSpec 红线）。
5. ❌ **Refresh Token 撤销列表（jti/黑名单）**：依赖反向映射 Set + 一次性消费，撤销直接清 Set 即可满足 MVP，不引入额外 jti 机制。
