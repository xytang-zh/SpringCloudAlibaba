## 1. 网关改动

- [x] 1.1 在 `SaAuthWebFilter` 新增 `isAuthServicePath(String path)` 判断（`path.startsWith("/api/auth")`），并添加注释说明「auth 是 Token 签发/治理服务，保留 Authorization 供其 checkLogin/logout 使用，是唯一例外」
- [x] 1.2 `buildAuthedExchange`：auth 路径保留 `Authorization` 头（仅写入 `X-Login-Id`），其余路径维持「移除 `Authorization` + 写入 `X-Login-Id`」现状
- [x] 1.3 `stripAuthorization`（游客/失效 Token 降级）：auth 路径保留 `Authorization` 头放行（由 auth 自身区分 21007 过期 / 21009 未登录），其余路径维持现状
- [x] 1.4 同步更新 `SaAuthWebFilter` 类 Javadoc，标注 auth 路径透传特例及理由

## 2. 构建与验证

- [x] 2.1 编译网关：`mvn compile -pl spring-cloud-gateway -am`（触发 checkstyle，确认无违规）
- [x] 2.2 重启网关（auth 无需改动），用有效 Token 调 `GET /api/auth/me` 经网关预期 200 且返回用户信息
- [x] 2.3 调 `POST /api/auth/logout` 经网关预期 200，且 Redis 中该 Token 会话被删除（`StpUtil.logout()` 生效）
- [x] 2.4 游客（无 Token）调 `GET /api/auth/me` 预期仍 401（未登录语义不变）；携带过期 Token 预期 21007 而非网关 401
- [x] 2.5 回归：system/blog 接口（如 `/api/system/users`、文章列表）行为不变（下游不出现 `Authorization` 头），`/api/auth/sso/**`、`/api/auth/register` 匿名端点正常

## 3. 规格同步

- [x] 3.1 运行 `openspec sync` 将 gateway-auth delta 合入主规格 `openspec/specs/gateway-auth/spec.md`
- [x] 3.2 端到端复核前端连带表现：刷新页面后 userInfo 正常加载（顶栏昵称/头像显示），发表评论昵称恢复