## MODIFIED Requirements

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

## ADDED Requirements

### Requirement: 权限点来自角色→菜单映射

系统 SHALL 按「角色 → 菜单 perms」链路返回用户权限点：用户权限点由其角色关联的菜单下挂按钮权限码（`sys_menu.perms`）推导；`super_admin` 角色 SHALL 恒返回全权限通配符。

#### Scenario: 普通角色权限点来自菜单

- **WHEN** 查询普通角色（USER/AUTHOR/ADMIN）用户的权限码列表
- **THEN** 返回其角色关联菜单中按钮节点的 perms 集合（如 `blog:article:read`、`blog:comment:create`、`system:user:manage`）

#### Scenario: 超管权限点恒为通配符

- **WHEN** 查询 super_admin 角色用户的权限码列表
- **THEN** 返回 `*:*:*`，不依赖具体菜单 perms