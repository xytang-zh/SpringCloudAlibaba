## Why

`spring-cloud-common-satoken` 的 `StpInterfaceImpl` 对非超管用户返回空角色/权限列表（TODO T029），导致 `@SaCheckRole("ADMIN")` / `@SaCheckPermission("xxx")` 对普通用户不生效，管理接口只有 `@SaCheckLogin` 兜底，构成越权漏洞（违反 RBAC 安全红线）。需打通「StpInterface → Dubbo → system 服务」的权限数据链路并补上 Redis 缓存。

## What Changes

1. `spring-cloud-common-dubbo` 新增 `UserRpcService` 契约：`getRoleCodes(Long userId)` / `getPermissionCodes(Long userId)`，返回 `List<String>`。
2. `spring-cloud-system` 新增 `@DubboService` 提供者 `UserRpcServiceImpl`：角色经 `sys_user_role JOIN sys_role` 查询；权限点按「角色→权限常量映射」（USER/AUTHOR/ADMIN）返回，SQL 注释标明后续补表。
3. `StpInterfaceImpl` 改造：非超管通过 `@DubboReference(check=false)` 调用 system 服务，结果缓存到 Redis（Key 复用 `CacheKeyConstants.USER_ROLES`/`USER_PERMS`，TTL 30min ± 10% 随机）；超管（loginId=0）保持通配符快捷返回。
4. `spring-cloud-common-satoken` POM 增加 `spring-cloud-common-dubbo` 与 `dubbo-spring-boot-starter` 依赖。
5. system 服务补齐 Dubbo 能力：启动类加 `@EnableDubbo`、POM 加 `dubbo-spring-boot-starter` + `spring-cloud-common-dubbo`、Nacos 快照补 system 服务级 dubbo 段（tri 协议 20882 + Nacos 认证三处参数）。
6. 因 auth 服务共享 `StpInterfaceImpl`，`spring-cloud-auth.yaml` 同步补 dubbo consumer 配置（端口表已有 20881 规划）。
7. 核心越权管理端点补角色注解：文章审核 audit、待审核列表、评论审核（`@SaCheckRole("ADMIN")`），作为验收用例。

## Capabilities

### New Capabilities

- `stp-permission`: StpInterface 权限/角色查询的服务化实现——Dubbo 调用 system 获取角色/权限、Redis 缓存策略（Key/TTL/失效）、角色→权限常量映射，以及非超管 `@SaCheckRole`/`@SaCheckPermission` 生效的验收契约。

### Modified Capabilities

- `super-admin-authentication`: 「非超管权限查询行为不变（当前为空列表）」需求变更——非超管现应返回真实角色/权限列表（经 Dubbo + Redis）。
- `dubbo-rpc`: RPC 契约从 article↔comment 扩展出 `UserRpcService`（system 提供，业务服务/Auth 消费），约定新增契约的方法签名与角色/权限返回语义。

## Non-goals

- 不新增 `sys_permission`/`sys_role_menu` 权限基础表与菜单数据（沿用角色→权限常量映射，后续补表）。
- 不为全部管理端点补 `@SaCheckRole`/`@SaCheckPermission`（仅审核类越权端点，其余留待后续任务）。
- 不做角色变更时的主动缓存清理（本任务依赖 TTL 30min 兜底；system 暂无角色分配接口可触发）。
- 不引入 `@DubboReference` 之外的软依赖规避方案（统一给 auth 补 dubbo 配置）。

## Impact

- **后端模块**：
  - `spring-cloud-common-dubbo`：新增 `com.xytang.common.dubbo.UserRpcService`
  - `spring-cloud-system`：新增 `com.xytang.system.rpc.UserRpcServiceImpl`、启动类加 `@EnableDubbo`、POM 加 dubbo 依赖
  - `spring-cloud-common-satoken`：`StpInterfaceImpl` 改造、POM 加依赖
  - `spring-cloud-article`：`ArticleController` 审核/待审核端点补 `@SaCheckRole`
  - `spring-cloud-comment`：`CommentController` 审核端点补 `@SaCheckRole`
- **配置**：`script/sql/mysql/03-nacos-config.sql` 的 `spring-cloud-system.yaml` 与 `spring-cloud-auth.yaml` 补 dubbo 段（唯一可重放数据源）。
- **依赖**：父 POM 已管理 `dubbo-bom 3.3.6`，子模块仅引用 `dubbo-spring-boot-starter`（system 新增）。