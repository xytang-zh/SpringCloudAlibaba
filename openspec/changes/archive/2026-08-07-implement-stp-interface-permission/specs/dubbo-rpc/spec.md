## ADDED Requirements

### Requirement: 用户权限 RPC 契约

系统 SHALL 在 `spring-cloud-common-dubbo` 中定义 `UserRpcService` 契约，提供 `getRoleCodes(Long userId)` 与 `getPermissionCodes(Long userId)` 两个方法，均返回 `List<String>`；system 服务 SHALL 实现并暴露该契约，业务服务与认证中心 SHALL 通过 Dubbo 消费以获取用户角色/权限。

#### Scenario: system 暴露 UserRpcService

- **WHEN** system 服务启动
- **THEN** 以 `@DubboService` 暴露 `UserRpcService` 到注册中心，调用方可通过 Nacos 发现（Triple 协议 + Nacos 认证参数与 article/comment 对齐）

#### Scenario: 调用方获取用户角色与权限

- **WHEN** 调用方以用户 ID 调用 `getRoleCodes` / `getPermissionCodes`
- **THEN** 返回该用户的角色码列表与权限点列表（角色经 `sys_user_role JOIN sys_role` 查询，权限点经角色→常量映射）