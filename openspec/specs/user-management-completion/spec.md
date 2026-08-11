# user-management-completion Specification

## Purpose
补齐系统用户管理能力：管理员可对任意用户执行踢下线，且用户管理全部接口统一受 `system:user:manage` 权限点保护，防止匿名与越权访问。
## Requirements
### Requirement: 管理员踢用户下线

系统 SHALL 提供 `POST /api/system/users/{id}/kickout` 接口，供管理员将指定用户当前登录态踢下线；被踢用户的下一次请求 SHALL 被判定为登录态失效并跳转登录页；接口 SHALL 仅具有 `system:user:manage` 权限点的用户可调用。

#### Scenario: 管理员踢下线成功

- **WHEN** 具有 `system:user:manage` 权限的管理员对某在线用户调用踢下线接口
- **THEN** 该用户会话被立即终止，其后续请求返回登录态失效业务码，前端跳转登录页

#### Scenario: 无权限用户被拒

- **WHEN** 不具备 `system:user:manage` 权限的用户调用踢下线接口
- **THEN** 返回 HTTP 403（业务码 2xxx），不产生任何会话变更

### Requirement: 用户管理接口鉴权补全

系统 SHALL 对用户管理全部管理端点（分页查询、详情、新增、修改、重置密码、启用/禁用、解锁、删除、踢下线）标注 `@SaCheckPermission("system:user:manage")`，无该权限点的用户访问 SHALL 返回 HTTP 403（业务码 2xxx）。

#### Scenario: 管理员可访问全部管理端点

- **WHEN** 具有 `system:user:manage` 权限的用户访问任一用户管理端点
- **THEN** 请求正常执行并返回业务结果

#### Scenario: 普通用户访问被拒

- **WHEN** 普通用户（如 USER/AUTHOR 角色）直接调用用户管理端点
- **THEN** 返回 HTTP 403（业务码 2xxx），不泄露任何用户数据

