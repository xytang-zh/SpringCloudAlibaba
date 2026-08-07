# Proposal: Nacos 配置化的超级管理员(root)

## Why

系统已有 `admin` 种子账号 + `super_admin` 角色,但账号密码哈希存在数据库,一旦遗忘管理员凭据将无法登录。本项目为学习项目,希望提供一个**明文存储在 Nacos 配置中**、不落数据库的超级管理员账号 `root / Abcd1234`,拥有全部权限,登录时优先识别,避免管理员遗忘账号密码。

## What Changes

- **Nacos 配置**(`spring-cloud-auth.yaml` 服务级配置):新增 `security.super-admin.username` / `security.super-admin.password` 两个配置项,明文存储 `root` / `Abcd1234`。
- **`spring-cloud-auth`**:
  - 新增 `SuperAdminProperties` 配置类(`@ConfigurationProperties(prefix = "security.super-admin")` + `@RefreshScope`),读取超管账号密码。
  - `AuthServiceImpl.login()` 增加超管分支:当 `account` 等于超管用户名时,**不查询 `sys_user` 表**,改为与 Nacos 配置中的明文密码直接比对;比对通过则签发会话。
  - `doLogin()` 对超管跳过 `updateById`(超管不落库,无 last_login_time/ip 可更新)。
  - `currentUser()` 对超管 ID 返回虚拟用户信息(用户名 `root`、昵称超级管理员、角色 `super_admin`、权限 `*:*:*`),避免查库为空抛 `UserNotFoundException`。
- **`spring-cloud-common-core`**:`CommonConstants` 新增 `SUPER_ADMIN_ID = 0L`(超管固定 loginId,不与雪花 ID 冲突)与 `SUPER_ADMIN_PERMS = "*:*:*"`(全权限通配符,与 `AuthConstants.SUPER_ADMIN_PERMS` 值一致)。
- **`spring-cloud-common-satoken`**:`StpInterfaceImpl` 实现超管分支——`getPermissionList` 对超管 ID 返回 `[*:*:*]`,`getRoleList` 返回 `[super_admin]`,使"超级管理员拥有所有权限"真正生效;非超管仍返回空列表(保持现状,后续走 Dubbo)。
- **测试**:`AuthServiceTest` 补充超管登录成功 / 密码错误 / 用户名不匹配三个用例。

> ⚠️ 与既有 `nacos-config` spec 冲突:该 spec 要求"敏感凭据外置环境变量,禁止明文写 Nacos"。本变更为此学习项目特例,**仅对超级管理员凭据**豁免该规则(见 Modified Capabilities)。

## Capabilities

### New Capabilities

- `super-admin-authentication`: 超级管理员账号密码明文存储于 Nacos 配置、登录时优先识别超管并签发全权限会话、超管用户信息查询的完整能力。

### Modified Capabilities

- `nacos-config`: 豁免"敏感凭据外置环境变量、禁止明文写 Nacos"条款,限定**仅超级管理员凭据**允许明文存储于 `spring-cloud-auth.yaml`(学习项目特例);其余凭据规则不变。

## Impact

- **affected modules(后端)**:
  - `spring-cloud-alibaba/spring-cloud-auth`(login 流程、currentUser、新增配置类、常量)
  - `spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-core`(`CommonConstants` 新增超管常量)
  - `spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-satoken`(`StpInterfaceImpl` 超管分支)
- **基础设施**:Nacos 服务级配置 `spring-cloud-auth.yaml` 需在控制台新增 `security.super-admin.*` 配置(仓库不落明文,仅提供说明)。
- **行为影响**:新增 `root` 超管登录通道;普通用户登录流程、接口契约、`R<T>` 响应格式不变;前端无改动(登录框直接输入 `root` / `Abcd1234` 即可,ID 以 string 接收)。
- **验证方式**:后端 `mvn checkstyle:check` + `mvn test -pl spring-cloud-auth -am`;启动 auth 服务后手工验证 root 登录、currentUser、权限通配符。

## Non-goals

- 不把 `root` 写入 `sys_user` 表(超管纯 Nacos 配置驱动)。
- 不实现完整的 `StpInterfaceImpl` 数据库权限查询(非超管仍为空列表,交由后续 change 通过 Dubbo 完善)。
- 不修改前端代码(前端无感知,走既有登录接口)。
- 不修改 `nacos-config` 其余规则,仅豁免超管凭据一项。
- 不为超管提供注册 / 改密 / 禁用的写操作(超管账号由 Nacos 配置直接维护,改配置即改凭据)。