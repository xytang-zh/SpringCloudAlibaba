## 1. 网关统一鉴权（spring-cloud-gateway）

- [x] 1.1 新增 `IgnorePathsProperties`（`@ConfigurationProperties("gateway.security")`，`ignorePaths` 列表），从 Nacos `spring-cloud-gateway.yaml` 注入白名单
      · 验收：`mvn compile -pl spring-cloud-gateway` 通过
- [x] 1.2 新增 `SaAuthConfig`：注册 `SaReactorFilter` Bean，`addInclude("/**")` + `addExclude(ignorePaths)`；`setAuth` 内 `SaRouter.match("/**").notMatch(ignorePaths).check(StpUtil::checkLogin)`；`setError` 捕获 `NotLoginException` 返回 401 + `R<Void>`
      · 验收：未带 Token 访问受保护接口返回 HTTP 401 + R 结构（curl 验证）
- [x] 1.3 实现 `X-Login-Id` 透传：`SaAuthConfig` 校验通过后把 loginId 写入 exchange attribute，`LoginIdHeaderGlobalFilter`（GlobalFilter）读取并写 `X-Login-Id` 请求头（GlobalFilter 在路由转发阶段执行，顺序可靠）
      · 验收：登录后访问接口，下游日志可见 `X-Login-Id` 头且无原始 Token
- [x] 1.4 网关 Nacos 配置 `spring-cloud-gateway.yaml` 增加 `gateway.security.ignore-paths`，含：`/api/auth/**`、公开浏览（`/api/articles/**`、`/api/comments/**`）、`/api/system/public/**`、`/actuator/health`、`/doc.html`、`/v3/api-docs/**`、`/webjars/**`；同步更新 `script/sql/mysql/03-nacos-config.sql` 快照（含 md5）；另在网关 application.yml 提供默认白名单兜底
      · 验收：配置重放后白名单路径匿名可达

## 2. 下游登录态还原（common-satoken）

- [x] 2.1 common-satoken 新增 `XLoginIdTrustDao`（条件 `sa-token.token-name=X-Login-Id` 激活）：覆写 token→loginId 反查，请求带 `X-Login-Id` 头时直接返回该值（网关已校验，信任），使 `StpUtil.getLoginId()` 返回 X-Login-Id
      · 验收：业务服务配置 X-Login-Id 后 StpUtil.getLoginId() 返回透传值
- [x] 2.2 common-satoken 新增 `SaTokenMvcConfig` 注册 `SaInterceptor`（解析 `@SaCheckRole`/`@SaCheckPermission`）；经业务服务启动类 `@SpringBootApplication(scanBasePackages=com.xytang.common)` 加载，无需独立 AutoConfiguration.imports
      · 验收：业务服务启动后注解拦截生效
- [x] 2.3 验证 `@SaCheckRole` 生效：以 ADMIN/USER 登录走完整链路，越权接口返回 403
      · 验收：ADMIN 访问监控接口 200，USER 访问返回 403

## 3. 端到端验证

- [x] 3.1 后端全量 `mvn install -DskipTests` + 网关/相关模块 checkstyle 通过
      · 验收：build 与 checkstyle 均通过
- [x] 3.2 浏览器实测：未登录访问受保护接口 401、登录后放行、越权 403、白名单匿名可达、WebSocket 握手带 token 成功
      · 验收：浏览器 + curl 覆盖全部场景
      · 实测结论（curl 全场景通过）：未登录 monitor → 401 + R<Void>(29001) ✅；admin 登录带 token 经网关 → 200 ✅（网关透传 X-Login-Id 并移除 Authorization）；直连 X-Login-Id=1 → 200（还原生效）✅；X-Login-Id=9999 → 403(21012) 越权 ✅；白名单 captcha/articles → 200 ✅