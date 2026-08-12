## Why

当前系统存在「超级管理员 / 管理员 / 用户」三角色模型，但学习场景下 `super_admin`（root 账号）与 `admin`（admin 账号）职权重叠、权限边界模糊，且两套管理员账号并存增加初始化与维护成本。需要将角色收敛为「管理员(ADMIN) / 用户(USER)」两种，管理员账号收敛为唯一一条 `admin123`，并统一登录密码强度规则（8-20 位、四类字符至少三种），降低学习环境的认知负担。

## What Changes

- **BREAKING** 角色模型收敛：删除 `super_admin` 角色（role_id=1）与 root 账号（id=9001），仅保留 `admin`（role_id=2，permission_level=99）与 `user`（role_id=3，permission_level=10）
- **BREAKING** admin 角色全量继承原 super_admin 权限：原 super_admin 的 `system_role_menu` 分配并入 admin；`*:*:*` 通配符权限与全权限放行逻辑从 `super_admin` 角色转移到 `admin` 角色（StpInterfaceImpl / RbacContext / CommonConstants 常量）
- **BREAKING** 管理员账号收敛：docker 初始化脚本（`04-sca-system-tables.sql`、`07-sca-seed.sql`）只保留一条管理员账号 `admin123`（昵称「管理员」，密码明文 `Admin123456`），删除 root 账号；保留 alice01/bobuser/caroluser 三个 user 种子账号
- **BREAKING** `SuperAdminBootstrapInitializer` 类改名为 `AdminBootstrapInitializer`，`resetSuperAdmin()` 方法改名为 `resetAdmin()`，兜底账号改为 `admin123` / 「管理员」 / `Admin123456`
- 最后一个管理员保护：`LastSuperAdminException` 与 `guardLastSuperAdmin` 从保护 super_admin 角色改为保护 `admin` 角色（role_id=2），防止最后一个管理员被禁用/删除
- 密码规则统一：前后端所有密码入口（登录、注册、个人修改密码、管理员重置密码、创建用户密码）校验为「长度 8-20 位，且大小写字母、数字、特殊符号四类中至少包含三种」
- 清理前端 `SUPER_ADMIN` 相关角色枚举展示（UserList.vue、@sca/types system.ts / auth.ts）与后端 `super_admin` 特判引用

## Capabilities

### New Capabilities

- 无

### Modified Capabilities

- `super-admin-bootstrap`: 启动兜底逻辑从重置 root 超管改为重置 admin123 管理员（resetAdmin）
- `super-admin-authentication`: 超管数据库凭据与全权限认证链路改为管理员 admin123 的对应链路
- `stp-permission`: 全权限通配符判定角色从 `super_admin` 改为 `admin`，角色映射表删除 super_admin 行
- `db-schema-convention`: 角色表三角色等级模型改为双角色模型（admin/user）
- `user-auth`: 登录/注册密码校验规则改为 8-20 位且四类字符至少三种

## Non-goals

- 不改动 user 角色的权限点集合（作者能力仍并入 user）
- 不改动菜单树结构、路由与页面组件（仅调整 role_menu 分配归属）
- 不引入密码规则的正则独立库或自定义注解基础设施（沿用 @Pattern / 前端 validator 模式）
- 不迁移历史存量生产数据（仅调整 docker 初始化脚本与启动兜底，学习环境重建库即生效）

## Impact

- 后端 `spring-cloud-system`：`SuperAdminBootstrapInitializer`（改名）、`UserServiceImpl.resetAdmin()`、`UserService` 接口、`guardLastSuperAdmin` 保护目标、`UserController` 引用、`UserServiceImplTest`/`UserServiceImplTest`、`UserVO`、CommonConstants 常量（SUPER_ADMIN_ROLE_ID/CODE/PERMS 删除或转移）
- 后端 `spring-cloud-common`：`StpInterfaceImpl`（super_admin → admin 通配符）、`RbacContext.isSuperAdmin`、`LastSuperAdminException`（若保留则语义调整）、`UserRpcService`/`UserRpcServiceImpl` 角色码引用
- 后端 `spring-cloud-auth`：`AuthServiceImpl` 中 super_admin 相关引用、`RegisterDTO`/`PasswordUpdateDTO`/`LoginDTO` 密码校验注解
- 前端 `vue-web-ui`：`Login.vue` 密码规则（登录+注册）、`home/Password.vue` 个人改密规则、`system/UserList.vue` 管理员重置密码与角色展示、`packages/types` system.ts / auth.ts 角色枚举
- 数据库脚本：`script/sql/mysql/04-sca-system-tables.sql`（删除 super_admin 角色与 root 用户、admin123 账号、role_menu 归属调整）、`07-sca-seed.sql`（管理员密码 UPDATE 调整）
- 规格文档：`openspec/specs/` 下 5 个能力域 spec 的 delta 更新