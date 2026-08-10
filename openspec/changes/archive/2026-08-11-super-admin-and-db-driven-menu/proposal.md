# 超级管理员入库与菜单数据库驱动

## Why

当前超级管理员账号密码以明文存于 Nacos 配置，登录走"不查 `sys_user` 表"的特殊通道，与数据库 RBAC 脱节；前端左侧菜单（首页菜单 + 个人主页菜单）完全硬编码在 `vue-web-ui/src/constants/menu.ts`，后端 `sys_menu` / `sys_role_menu` 表虽已建却是空的，角色-菜单权限无法通过数据维护。需要把超管改为数据库初始化自动插入、菜单改为数据库驱动，让 "用户 → 角色 → 菜单" 的 RBAC 链路真正闭环。

## What Changes

- **超管入库（BREAKING）**：Flyway 新增迁移，插入 `root` 用户（密码 `Abcd1234` 的 Argon2id 哈希）并关联 `super_admin` 角色；删除 Nacos `security.super-admin.*` 配置与登录特殊通道，所有账号统一走数据库校验；现有 `admin` 用户解除 `super_admin` 关联、降级为普通管理员（ADMIN 角色）。
- **菜单表增强**：`sys_menu` 新增 `menu_scope` 字段区分作用域（`1`=首页公开菜单、`2`=个人主页菜单）；插入全部菜单数据（公开菜单 5 项 + 个人主页分组菜单 15 项）与角色-菜单分配（`super_admin`/`ADMIN` 看全部主页菜单，`USER`/`AUTHOR` 看基础+内容管理，首页菜单不参与角色分配）。
- **菜单查询接口**：新增 `GET /api/system/menus/public`（首页菜单，游客无需登录）与 `GET /api/system/menus/my`（当前登录用户主页菜单树，依据 `X-Login-Id` 查角色→角色菜单→组装树）。
- **超管判定重构**：`StpInterfaceImpl` 超管判定从"固定保留 ID=0"改为"角色列表含 `super_admin`"，保证 root 入库后管理权限不丢失。
- **前端菜单动态化**：删除 `constants/menu.ts` 中硬编码菜单数据（保留类型定义），左侧菜单改为从接口拉取；个人主页路由改为登录后按菜单树 `addRoute` 动态注册，路由守卫配合角色校验。
- **配置同步**：删除 `script/sql/mysql/03-nacos-config.sql` 快照中的 `security.super-admin` 段。

## Capabilities

### New Capabilities

- `db-driven-menu`: 菜单数据由数据库管理（`menu_scope` 作用域、树形结构、按用户角色查询），前端左侧菜单与个人主页动态路由由接口返回的数据驱动，替代前端硬编码。

### Modified Capabilities

- `super-admin-authentication`: 超管凭据由 Nacos 明文配置迁移为数据库 `root` 用户（Flyway 初始化插入），登录统一走数据库校验，删除"不落库"特殊通道。
- `stp-permission`: 超管身份判定由固定保留 ID（0）改为基于数据库角色 `super_admin`，确保 root 入库后角色与全权限通配符仍生效。

## Non-goals

- 不改验证码、登录风控、SSO、OAuth2 等认证流程，仅拆除超管特殊登录分支。
- 不把博客演示数据（文章/专栏/alice/bob/carol 等）改为自动执行，`seed.sql` 保持手动。
- 不实现菜单的在线增删改管理页面，菜单数据维护先通过 SQL 脚本。
- 不改变现有 `GET /api/system/menus/tree` 管理接口的语义（仍返回全量菜单树）。
- 不调整网关、路由转发、CORS 等网关层行为。

## Impact

- **后端 affected modules**：
  - `spring-cloud-auth`：`AuthServiceImpl`（删除超管分支）、`SuperAdminProperties`（删除）、`AuthServiceImplTest`（同步调整）。
  - `spring-cloud-common-satoken`：`StpInterfaceImpl`（超管判定改为角色）。
  - `spring-cloud-common-core`：`CommonConstants.SUPER_ADMIN_ID`（若不再被引用则标记废弃）。
  - `spring-cloud-system`：Flyway 新增 `V1.3.0__init_rbac_menu_data.sql`（`menu_scope` 字段 + 菜单数据 + 角色菜单分配 + root 用户 + admin 降级）；`MenuController` / `MenuService` / `MenuMapper`（新增 public/my 查询）。
  - 配置：`script/sql/mysql/03-nacos-config.sql` 删除 super-admin 段。
- **前端 affected modules**：
  - `vue-web-ui/src/constants/menu.ts`（删除硬编码数据，保留类型）。
  - `vue-web-ui/src/router/index.ts`（个人主页动态路由）。
  - `vue-web-ui/src/store/user.ts`、`layout.ts`（登录后拉菜单、注册路由）。
  - `vue-web-ui/src/layouts/DashboardLayout.vue`、`PublicLayout.vue`、`components/SideMenu.vue`（菜单数据源改为接口）。
  - `vue-web-ui/packages/api`（新增菜单接口封装）。
- **数据**：MySQL `sca_system` 库 `sys_menu` / `sys_role_menu` / `sys_user` / `sys_user_role`。
- **依赖**：无新增第三方依赖。