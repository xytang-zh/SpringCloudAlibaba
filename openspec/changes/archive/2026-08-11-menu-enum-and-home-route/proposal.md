# 菜单类型字符串枚举化与个人主页 /home 迁移

## Why

当前菜单模型存在两个结构问题：一是 `menu_type` 用数字（1=目录/2=菜单/3=按钮）表达，可读性差且与前端约定割裂；二是存在"首页公开菜单/个人主页菜单"双作用域（`menu_scope`），首页左侧菜单栏与登录后个人主页菜单并存，导航职责重复。同时个人主页路由前缀 `/dashboard` 语义不清（dashboard 与首页 Home 概念混淆）。通过移除首页公开菜单、统一菜单类型为字符串枚举（DIRECTORY/MENU/BUTTON）、将个人主页前缀迁移为 `/home`，可让导航模型更简洁、语义更清晰，并将游客侧的写操作交互（写文章/消息/头像）统一归结到登录引导。

## What Changes

- **BREAKING**：`system_menu.menu_type` 列由 `SMALLINT` 改为 `VARCHAR`，取值 `DIRECTORY`/`MENU`/`BUTTON`（替代 1/2/3），后端新增 `MenuType` 枚举承载。
- **BREAKING**：删除 `system_menu.menu_scope` 列，不再区分"首页公开/个人主页"作用域，菜单全部归属个人主页。
- **BREAKING**：删除首页公开菜单数据（首页/关注/收藏/历史）与 `GET /api/system/menus/public` 接口及其前端 `fetchPublicMenus`。
- 网站首页（`/`）移除左侧菜单栏，公开页变为"顶栏 + 内容单栏"布局。
- **BREAKING**：删除公开路由 `/follows`、`/favorites`、`/history`，其能力收敛到个人主页（登录后经 `/home/follows`、`/home/favorites`、`/home/history` 访问）。
- **BREAKING**：个人主页路由前缀 `/dashboard` 整体迁移为 `/home`（前端路由定义、后端菜单数据 `path`、头像跳转目标全部改为 `/home`）。
- 顶栏行为：未登录点击加号（写文章）/消息通知跳转登录页（携带 redirect 登录后回跳）；已登录点击头像跳转 `/home`；公开页（无左侧菜单）隐藏汉堡折叠图标，个人主页保留折叠功能。
- 前端 `MenuVO.menuType` 由 `number` 改为字符串枚举类型，`SideMenu`/`router` 按枚举判断目录与菜单。
- 保留 BUTTON 类型与 `perms` 权限点（`system_menu` 中 `menu_type=BUTTON`、`UserRpcService.getPermissionCodes` 权限校验逻辑不变）。

## Capabilities

### New Capabilities
- `menu-model`: 菜单数据模型与枚举规范——`menu_type` 字符串枚举（DIRECTORY/MENU/BUTTON）、删除 `menu_scope` 与首页公开菜单、菜单接口契约（仅保留 `/menus/my`）。

### Modified Capabilities
- `public-browse`: 首页移除左侧菜单栏、公开关注/收藏/历史路由收敛到个人主页、顶栏行为（未登录写操作引导登录、已登录头像跳 /home、公开页隐藏汉堡图标）。
- `dashboard`: 登录后统一跳转 `/home`（替代 `/dashboard`）、角色化菜单渲染改为基于字符串枚举（DIRECTORY/MENU/BUTTON）。

## Impact

- 后端：`spring-cloud-system`（`Menu` 实体、`MenuMapper`、`MenuServiceImpl`、`MenuController`、`MenuVO`、权限点查询）；数据初始化脚本 `script/sql/mysql/04-sca-system-tables.sql`（`system_menu` 表结构与菜单数据）；`UserRpcServiceImpl` 的 `menu_type=BUTTON` 权限点查询适配字符串。
- 前端：`vue-web-ui/src/components/NavBar.vue`、`SideMenu.vue`、`layouts/PublicLayout.vue`、`layouts/DashboardLayout.vue`、`router/index.ts`、`store/user.ts`、`constants/menu.ts`；`@sca/types`（`MenuVO`）；`@sca/api`（`menu.ts` 移除 `fetchPublicMenus`）。
- 文档：`openspec/specs/public-browse`、`openspec/specs/dashboard` 需求更新；本变更新增 `menu-model` 规格。

## Non-goals

- 不做菜单在线管理页面（增删改仍靠 SQL 维护）。
- 不改变登录/认证逻辑本身，仅调整前端跳转行为与目标路径。
- 不迁移 `/messages` 等独立布局页路径（保持 `/messages`）。
- 不改变 BUTTON 权限点与 `perms` 的权限校验语义。