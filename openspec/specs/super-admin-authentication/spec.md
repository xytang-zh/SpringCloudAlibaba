## Purpose

为学习项目提供不落数据库的超级管理员通道:账号密码明文存储于 Nacos 配置,登录时优先识别超管并签发拥有全部权限的会话,支持超管用户信息查询,避免管理员遗忘账号密码。

## Requirements

### Requirement: 超管凭据明文存储于 Nacos 配置

超级管理员的账号与密码 MUST 以明文形式存储于 Nacos 服务级配置 `spring-cloud-auth.yaml` 的 `security.super-admin.username` 与 `security.super-admin.password` 两个配置项,不写入 `sys_user` 表。当配置项缺失或为空时,超管登录通道 MUST 不生效,登录流程回退为普通数据库用户校验。

#### Scenario: 配置存在时超管通道生效
- **WHEN** `security.super-admin.username` 与 `security.super-admin.password` 在 `spring-cloud-auth.yaml` 中已配置
- **THEN** 使用该用户名密码可登录为超级管理员,且 `sys_user` 表中无对应记录

#### Scenario: 配置缺失时超管通道禁用
- **WHEN** `security.super-admin.username` 或 `security.super-admin.password` 为空或未配置
- **THEN** 登录流程不进入超管分支,按普通数据库用户流程校验

### Requirement: 登录时优先识别超级管理员

账号密码登录接口 MUST 在通过验证码与账号锁定检查后,先判断登录账号是否等于超管用户名;等于时 MUST 与 Nacos 配置中的明文密码直接比对,不查询 `sys_user` 表;不等于时 MUST 走原有数据库用户校验流程。超管密码比对失败 MUST 与普通登录一致地计入失败次数并返回统一的"账号或密码错误"提示,不暴露密码来源差异。

#### Scenario: 超管凭据正确登录成功
- **WHEN** 登录账号等于超管用户名,且密码与 Nacos 配置的明文超管密码一致
- **THEN** 登录成功并签发会话,返回的会话中用户 ID 为超管保留 ID、角色含 `super_admin`、权限含全权限通配符

#### Scenario: 超管密码错误
- **WHEN** 登录账号等于超管用户名,但密码与 Nacos 配置的明文超管密码不一致
- **THEN** 登录失败,返回统一的"账号或密码错误",并计一次登录失败

#### Scenario: 普通用户登录不受影响
- **WHEN** 登录账号不等于超管用户名
- **THEN** 完整走原数据库用户登录流程(查 `sys_user`、Argon2id 校验、状态检查),行为与变更前一致

### Requirement: 超级管理员拥有全部权限

超级管理员登录后 MUST 通过权限查询接口获得全部权限点(`*:*:*` 通配符)与 `super_admin` 角色,使所有 `@SaCheckPermission` / `@SaCheckRole` 校验对超管放行;非超管用户 MUST 通过 Dubbo 调用 system 服务的 `UserRpcService` 返回其真实角色码与权限点列表,结果缓存到 Redis。

#### Scenario: 超管权限查询返回通配符
- **WHEN** 以超管会话调用权限查询(`getPermissionList`)
- **THEN** 返回至少包含 `*:*:*` 的权限点列表,且角色查询返回 `super_admin`

#### Scenario: 非超管权限查询返回真实角色与权限
- **WHEN** 以非超管会话调用权限查询
- **THEN** 返回该用户在 system 服务中的角色码（USER/AUTHOR/ADMIN）与对应角色→权限映射的权限点列表,且结果缓存到 Redis

### Requirement: 超级管理员用户信息可查询

超管登录后调用当前用户信息接口 MUST 返回可用的用户信息(用户名、昵称、角色、权限),不得因数据库无记录而报"用户不存在"。

#### Scenario: 超管获取当前用户信息
- **WHEN** 以超管会话调用当前用户信息接口
- **THEN** 返回用户名 `root`、昵称超级管理员、角色 `super_admin`、权限 `*:*:*` 的用户信息,响应正常