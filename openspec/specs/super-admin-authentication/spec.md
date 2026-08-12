## Purpose

定义超级管理员（`root`）的数据库凭据初始化与认证链路：账号密码落库于 `sys_user`，登录统一走数据库校验，超管登录后获得全权限通配符并可查询用户信息；废弃早前"凭据明文存于 Nacos 配置、绕过数据库"的实现。

## Requirements

## Requirements

### Requirement: 超管凭据预置于数据库

管理员的账号与密码 MUST 以数据库 `system_user` 记录形式初始化：docker 初始化脚本插入 `admin123` 用户（密码 `Admin123456` 的 Argon2id 哈希），并通过 `role_id` 关联 `admin` 角色；不再存在 `root` 超管账号与 `super_admin` 角色。

#### Scenario: 数据库存在管理员记录

- **WHEN** 数据库初始化完成后查询 `system_user` 与 `system_role`
- **THEN** 存在用户名为 `admin123` 的管理员记录，密码为 Argon2id 哈希，`role_id` 关联 `admin` 角色；不存在用户名为 `root` 的记录与 `super_admin` 角色行

#### Scenario: Nacos 不再配置超管

- **WHEN** 检查 `spring-cloud-auth.yaml` 配置内容
- **THEN** 不包含 `security.super-admin` 配置段，且任何配置中不出现 `super_admin` 凭据

### Requirement: 登录统一走数据库校验

账号密码登录接口 MUST 对全部账号（含管理员）统一走数据库校验流程：查询 `system_user`、Argon2id 密码比对、账号状态检查；MUST NOT 存在跳过数据库的明文密码比对分支。

#### Scenario: 管理员凭据正确登录成功

- **WHEN** 以 `admin123` / `Admin123456` 调用登录接口
- **THEN** 登录成功，走数据库用户校验流程，返回的会话用户 ID 为数据库中的 admin123 记录 ID，角色含 `admin`

#### Scenario: 管理员密码错误

- **WHEN** 以 `admin123` 登录但密码错误
- **THEN** 返回统一的"账号或密码错误"提示，并计一次登录失败

### Requirement: 超级管理员拥有全部权限

管理员登录后 MUST 通过权限查询接口获得全部权限点（`*:*:*` 通配符）与 `admin` 角色，使所有 `@SaCheckPermission` / `@SaCheckRole` 校验对管理员放行；管理员身份的判定 SHALL 基于数据库角色 `admin`，而非固定保留 ID。

#### Scenario: 管理员权限查询返回通配符

- **WHEN** 以 `admin123` 会话调用权限查询（`getPermissionList`）
- **THEN** 返回至少包含 `*:*:*` 的权限点列表，且角色查询返回 `admin`

#### Scenario: 非管理员权限查询返回真实角色与权限

- **WHEN** 以非管理员（`user` 角色）会话调用权限查询
- **THEN** 返回该用户在 system 服务中的角色码（`user`）与对应权限点列表，结果缓存到 Redis

### Requirement: 超级管理员用户信息可查询

管理员登录后调用当前用户信息接口 MUST 返回数据库中的 `admin123` 用户信息（用户名、昵称、角色、权限），相关信息来自 `system_user` 表记录。

#### Scenario: 管理员获取当前用户信息

- **WHEN** 以 `admin123` 会话调用当前用户信息接口
- **THEN** 返回用户名 `admin123`、昵称「管理员」、角色 `admin`、权限 `*:*:*` 的用户信息，响应正常
