## Purpose

让 Sa-Token 的 `@SaCheckRole` / `@SaCheckPermission` 对非超管用户真正生效：StpInterface 通过 Dubbo 调用 system 服务获取角色/权限，并以 Redis 缓存结果，形成完整的 RBAC 权限校验链路。

## ADDED Requirements

### Requirement: 非超管角色与权限经 Dubbo 查询

系统 SHALL 在 StpInterface 查询非超管用户（loginId != 0）的角色与权限时，通过 Dubbo 调用 system 服务的 `UserRpcService` 获取真实数据；system 服务未启动或 RPC 调用超时时，SHALL 返回空列表并记录 WARN 日志，不阻断登录与请求处理。

#### Scenario: 非超管角色查询返回真实角色

- **WHEN** 以普通用户（USER/AUTHOR/ADMIN）会话触发角色查询
- **THEN** 返回该用户在数据库中 `sys_user_role JOIN sys_role` 得到的角色码列表（如 USER / AUTHOR / ADMIN）

#### Scenario: system 服务不可用时降级

- **WHEN** system 服务未启动或 RPC 调用超时
- **THEN** 角色/权限查询返回空列表并记录 WARN 日志，`@SaCheck*` 校验按无权限处理，服务不报错、不阻断

### Requirement: 角色与权限结果缓存到 Redis

系统 SHALL 将非超管用户的角色/权限查询结果缓存到 Redis，Key 分别为 `spring-cloud:auth:user:roles:{userId}` 与 `spring-cloud:auth:user:perms:{userId}`，TTL 30 分钟 ±10% 随机；缓存命中时直接返回，未命中才调用 Dubbo 并将结果回填缓存。

#### Scenario: 缓存命中直接返回

- **WHEN** 同一用户因多次请求重复触发角色/权限查询
- **THEN** 第二次起从 Redis 读取结果，不再调用 Dubbo

#### Scenario: 缓存未命中回源并回填

- **WHEN** 用户首次触发角色/权限查询（无缓存）
- **THEN** 调用 Dubbo 获取结果并写入 Redis（TTL 30 分钟 ±10% 随机）

### Requirement: 权限点来自角色→常量映射

系统 SHALL 在 system 服务中按「角色→权限常量映射」返回用户权限点：USER 角色含 `blog:article:read`、`blog:comment:create`；AUTHOR 在 USER 基础上增加 `blog:article:create`、`blog:article:update:own`、`blog:article:delete:own`；ADMIN 在 AUTHOR 基础上增加 `blog:article:audit`、`blog:comment:audit`、`system:user:manage`。

#### Scenario: USER 角色权限点

- **WHEN** 查询 USER 角色用户的权限码列表
- **THEN** 返回 `[blog:article:read, blog:comment:create]`

#### Scenario: ADMIN 角色权限点

- **WHEN** 查询 ADMIN 角色用户的权限码列表
- **THEN** 返回 USER+AUTHOR+ADMIN 全部权限点（含 `blog:article:audit`、`blog:comment:audit`、`system:user:manage`）

### Requirement: 核心管理端点执行角色校验

系统 SHALL 对文章审核、待审核文章列表、评论审核三个管理端点标注 `@SaCheckRole("ADMIN")`：非 ADMIN 角色用户（USER/AUTHOR）访问返回 HTTP 403（业务码 2xxx），超管（super_admin）与 ADMIN 角色用户放行。

#### Scenario: 普通用户访问审核接口被拒

- **WHEN** USER 或 AUTHOR 角色用户调用文章审核、待审核文章列表、评论审核接口
- **THEN** 返回 HTTP 403，业务码 2xxx

#### Scenario: ADMIN 角色访问审核接口放行

- **WHEN** ADMIN 角色用户或超管（super_admin）调用同一接口
- **THEN** 正常返回业务结果，不报权限错误