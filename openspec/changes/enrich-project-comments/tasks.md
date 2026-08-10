# Tasks: 全仓库注释丰富与完善

> 执行原则（见 design.md）：
> - 每批完成 → `git diff` 逐行审查（仅允许注释行）→ 验收命令通过 → `docs(注释): ...` 提交
> - 注释规则严格遵循根 CLAUDE.md §7.4 与 design.md（`docs/12-注释规范.md` 已随 docs/ 目录删除），禁废话/翻译式注释，禁改业务逻辑
> - 粒度 ≤2 小时，一条任务只做一件事
>
> 执行记录（2026-08-10）：审计发现本变更描述的大多数文件已在 `config-explain-comments` 等先行变更中完成注释，本次仅补真实缺口（见 §8）。

## 1. 前置与收尾

- [x] 1.1 创建特性分支 `docs/comment-enrichment`（画定；执行采用「跳过所有 git 操作」，改由用户手动提交）
- [x] 1.2 收尾验证：全仓库 `mvn validate` 与 `pnpm typecheck` 全部通过

## 2. 批次 0：基础设施与配置脚本

- [x] 2.1 后端 `pom.xml` 按用途分组注释依赖、`<properties>` 版本属性补行尾用途说明。父 POM 已达标；本次补齐 9 个 common 子模块 + services/system 聚合 POM 的分组注释 —— 验收：`mvn validate` 通过
- [x] 2.2 `docker-compose.yml`（原 `docker/compose/docker-compose.infra.yml` 已迁移至 `script/docker/`）每个服务用途/端口/依赖注释 —— 现状已完善
- [x] 2.3 Flyway 迁移 SQL —— **N/A**：`infra-docker-managed` 变更已移除 `db/migration`，建表改由 docker-initdb 统一管理
- [x] 2.4 初始化 SQL 与脚本（现位于 `script/sql/{mysql,postgres,mongodb}/`）补表/字段 COMMENT 与脚本头说明；本次补 `02-nacos-schema.sql` 文件头用途说明 —— 其余已完善
- [x] 2.5 其余配置脚本：`Dockerfile`、`.env.example`、`vite.config.ts`、4 个 `application.yml` 均已完善；本次补 `packages/api/vitest.config.ts` 注释 —— 验收：`pnpm typecheck` 通过

## 3. 批次 1：spring-cloud-common 公共层（44 个 Java）

- [x] 3.1 `spring-cloud-common-core`：响应 `R`/`PageResult`、异常体系、工具类已达标（Javadoc 完整）；本次补 `CacheKeyConstants`/`HeaderConstants`/`CommonConstants` 常量字段说明与 `SystemException` 场景说明 —— 验收：`mvn validate` 通过
- [x] 3.2 `spring-cloud-common-web`：`RResponseAdvice`/`TraceIdFilter`/`PasswordEncoderConfig`/`GlobalExceptionHandler`/`OperationLogAspect` 已达标 —— 现状已完善
- [x] 3.3 `spring-cloud-common-redis`：`RedisConfig`/`DistributedLockAspect` 已包含「为什么这样集成」说明 —— 现状已完善
- [x] 3.4 `spring-cloud-common-mybatis`：`DataPermissionInnerInterceptor`/`MetaObjectHandlerImpl`/`MybatisPlusConfig` 已达标 —— 现状已完善
- [x] 3.5 `spring-cloud-common-satoken`：`XLoginIdTrustDao`/`StpInterfaceImpl`/`SaTokenMvcConfig` 已达标 —— 现状已完善
- [x] 3.6 `spring-cloud-common-dubbo`：`*RpcService`/DTO 已达标 —— 现状已完善

## 4. 批次 2：网关与认证中心

- [x] 4.1 `spring-cloud-gateway`：过滤器链/Javadoc 已达标；本次补 `GatewayExceptionHandler` 私有方法/变量注释 —— 验收：`mvn validate` 通过
- [x] 4.2 `spring-cloud-auth` 的 controller/service/impl：登录/验证码/风控多步逻辑 `// 1.` 步骤化已达标；本次补 `CaptchaServiceImpl`/`LoginRiskServiceImpl` 公共方法 Javadoc —— 验收：`mvn validate` 通过
- [x] 4.3 `spring-cloud-auth` 的 entity/dto/vo/enums/constant/exception/config：字段均已 `@Schema` 覆盖 —— 现状已完善

## 5. 批次 3：业务服务

- [x] 5.1 `spring-cloud-system`：entity/dto/vo/exception/常量/枚举与 Service 业务逻辑注释已达标（`@Schema` 全覆盖，ServiceImpl 有 Javadoc）—— 现状已完善
- [x] 5.2 **N/A**：`spring-cloud-article` 已随 `consolidate-blog-service` 合并入 `spring-cloud-blog`（其 `ArticleServiceImpl` 749 行含 28 个 Javadoc，已达标）
- [x] 5.3 **N/A**：`spring-cloud-comment` 已合并入 `spring-cloud-blog`（`CommentServiceImpl` 443 行含 19 个 Javadoc，已达标）

## 6. 批次 4：前端 packages

- [x] 6.1 `vue-web-ui/packages/api`：`request` 实例/各 service JSDoc/拦截器注释已达标 —— 现状已完善
- [x] 6.2 `vue-web-ui/packages/types`：类型/接口/枚举字段注释、雪花 ID string 约束已达标 —— 现状已完善
- [x] 6.3 `vue-web-ui/packages/utils` + `ui` + `uno-preset`：JSDoc/用途说明已达标；本次补 `vitest.config.ts` —— 验收：`pnpm typecheck` 通过

## 7. 批次 5：前端 src

- [x] 7.1 `vue-web-ui/src/views`（.vue）：组件顶部职责注释、模板区块、逻辑、scoped 样式分组已达标 —— 现状已完善
- [x] 7.2 `vue-web-ui/src/components` + `layouts`：用途注释/插槽说明已达标 —— 现状已完善
- [x] 7.3 `vue-web-ui/src/hooks` + `router` + `store` + `main.ts` + `App.vue`：JSDoc/路由守卫/Pinia 注释已达标 —— 现状已完善

## 8. 执行结论

本次审计发现：tasks.md 创建时（2026-08-04 前）描述的大多数注释缺口，已在 `config-explain-comments`、`config-explain-gateway-auth-pom`、`flatten-blog-package-structure` 等先行变更中完成。本次仅补真实缺口（9 个 POM 分组注释 + 3 个常量类 + 2 个 auth Service 方法 Javadoc + 网关 handler + 2 个 SQL/config 文件），共 18 个文件，纯注释改动，`mvn validate` 与 `pnpm typecheck` 均通过。