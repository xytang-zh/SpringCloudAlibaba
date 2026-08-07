## MODIFIED Requirements

### Requirement: 超级管理员拥有全部权限

超级管理员登录后 MUST 通过权限查询接口获得全部权限点(`*:*:*` 通配符)与 `super_admin` 角色,使所有 `@SaCheckPermission` / `@SaCheckRole` 校验对超管放行;非超管用户 MUST 通过 Dubbo 调用 system 服务的 `UserRpcService` 返回其真实角色码与权限点列表,结果缓存到 Redis。

#### Scenario: 超管权限查询返回通配符

- **WHEN** 以超管会话调用权限查询(`getPermissionList`)
- **THEN** 返回至少包含 `*:*:*` 的权限点列表,且角色查询返回 `super_admin`

#### Scenario: 非超管权限查询返回真实角色与权限

- **WHEN** 以非超管会话调用权限查询
- **THEN** 返回该用户在 system 服务中的角色码（USER/AUTHOR/ADMIN）与对应角色→权限映射的权限点列表,且结果缓存到 Redis