## Purpose

让 Sa-Token 的 `@SaCheckRole` / `@SaCheckPermission` 对非超管用户真正生效：StpInterface 通过 Dubbo 调用 system 服务获取角色/权限，并以 Redis 缓存结果，形成完整的 RBAC 权限校验链路。

## Requirements

### Requirement: 角色与权限经 Dubbo 查询，超管按角色判定

系统 SHALL 在 StpInterface 查询用户角色与权限时，通过 Dubbo 调用 system 服务的 `UserRpcService` 获取真实数据；超级管理员判定 SHALL 基于返回的角色列表中是否包含 `super_admin`，命中时 SHALL 返回全权限通配符与 `super_admin` 角色；system 服务未启动或 RPC 调用超时时，SHALL 返回空列表并记录 WARN 日志，不阻断登录与请求处理。

#### Scenario: 超管角色查询命中通配符

- **WHEN** 用户角色列表包含 `super_admin`（如 root）
- **THEN** 权限查询返回 `*:*:*` 通配符，角色查询返回 `super_admin`

#### Scenario: 普通用户角色查询返回真实数据

- **WHEN** 以普通用户（USER/AUTHOR/ADMIN）会话触发角色/权限查询
- **THEN** 返回该用户在数据库中 `sys_user_role JOIN sys_role` 得到的角色码列表与对应权限点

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

系统 SHALL 在 system 服务中按「角色→权限常量映射 + 等级继承」返回用户权限点：`user` 角色含 `blog:article:read`、`blog:comment:create`、`blog:article:create`、`blog:article:update:own`、`blog:article:delete:own`（原 AUTHOR 能力并入 user）；`admin` 在 user 基础上增加 `system:user:manage`（文章/评论无审核能力，审核权限点已随审核功能移除）；`super_admin` 拥有全部权限点。

#### Scenario: user 角色权限点

- **WHEN** 查询 user 角色用户的权限码列表
- **THEN** 返回 `[blog:article:read, blog:comment:create, blog:article:create, blog:article:update:own, blog:article:delete:own]`

#### Scenario: admin 角色权限点

- **WHEN** 查询 admin 角色用户的权限码列表
- **THEN** 返回 user + admin 全部权限点（含 `system:user:manage`）

#### Scenario: super_admin 全量权限点

- **WHEN** 查询 super_admin 用户的权限码列表
- **THEN** 返回全部权限点，包含所有低等级角色的权限

### Requirement: 核心管理端点执行角色校验

系统 SHALL 对评论管理列表与删除等管理端点标注 `@SaCheckRole`（`ADMIN` / `super_admin`）：角色等级低于 admin（即 `user` 角色）的用户访问返回 HTTP 403（业务码 2xxx）；`admin` 与 `super_admin` 角色用户放行（super_admin 经等级继承拥有 admin 全部权限）。

#### Scenario: 普通用户访问评论管理接口被拒

- **WHEN** user 角色用户调用评论管理列表接口
- **THEN** 返回 HTTP 403，业务码 2xxx

#### Scenario: admin 角色访问评论管理接口放行

- **WHEN** admin 角色用户或 super_admin 调用同一接口
- **THEN** 正常返回业务结果，不报权限错误

### Requirement: 权限点来自角色→菜单映射

系统 SHALL 按「角色 → 菜单 perms」链路返回用户权限点：用户权限点由其角色关联的菜单下挂按钮权限码（`sys_menu.perms`）推导；`super_admin` 角色 SHALL 恒返回全权限通配符。

#### Scenario: 普通角色权限点来自菜单

- **WHEN** 查询普通角色（USER/AUTHOR/ADMIN）用户的权限码列表
- **THEN** 返回其角色关联菜单中按钮节点的 perms 集合（如 `blog:article:read`、`blog:comment:create`、`system:user:manage`）

#### Scenario: 超管权限点恒为通配符

- **WHEN** 查询 super_admin 角色用户的权限码列表
- **THEN** 返回 `*:*:*`，不依赖具体菜单 perms