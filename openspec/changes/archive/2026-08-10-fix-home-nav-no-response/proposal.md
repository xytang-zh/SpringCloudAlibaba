## Why

登录后顶栏的「头像」「写文章加号」「我的主页 / 我的关注 / 我的收藏」等入口点击全部无反应。根因是前端 `router/index.ts` 的全局前置守卫依赖「首次点击 `/home/*` 时懒注册动态路由」，但存在**重复导航短路**缺陷：`/home` 动态路由（HomeCenter）尚未注册时，`push('/home/*')` 会命中兜底路由 `/:pathMatch(.*)*` 并重定向到 `/`；由于用户正停留在首页 `/`，vue-router 4 将这次导航判定为重复导航并短路，**前置守卫不执行**，动态路由永远没有机会注册，导航静默失败。此外，数据库 `system_menu.component` 仍为迁移前的旧值 `dashboard/*`（前端 `views/dashboard/` 已删除，组件已迁移到 `home/`、`article/` 等业务域目录），即便突破短路，动态路由组件也会全部回退到个人资料页。

## What Changes

- **修复动态路由注册时机（BREAKING，前端行为）**：`/home` 动态路由不再依赖「点击时守卫懒注册」，改为**应用启动时按登录态预注册**（`main.ts` 或 router 初始化后，若 `getToken()` 非空则拉取菜单并 `addRoute` 注册 HomeCenter）。使 `/home/*` 路由在用户任何点击前已存在，直接匹配，绕开重复导航短路。
- **守卫逻辑加固**：`beforeEach` 中保留「已登录访问 `/home` 但动态路由未注册时补注册」的兜底逻辑作为双保险；同时消除 `ensureDynamicRoutes` 内部 `fetchMenus` 异常导致导航中断的隐患（失败时 typo 安全降级，不阻断导航）。
- **同步数据库菜单组件路径（BREAKING，数据修正）**：将 `system_menu.component` 由旧值 `dashboard/Profile`、`dashboard/Write`、`dashboard/Follows`、`dashboard/Favorites` 等更新为新值 `home/Profile`、`article/Write`、`home/Follows`、`home/Favorites` 等（与 `04-sca-system-tables.sql` 声明一致），并清理旧菜单行 `2114`（文章管理）与旧按钮 `3006/3007`。`04-sca-system-tables.sql` 的 `INSERT ... ON DUPLICATE KEY UPDATE update_time` 不更新其他字段，需增补显式 `UPDATE` 语句保证已初始化环境重放后同步。
- **前端组件路径兜底修正**：`router/index.ts` 的 `lazyServiceView` 对未命中组件回退到 `home/Profile.vue` 的行为保留，但作为**最后兜底**；数据库同步后不应再触发该回退。

## Capabilities

### New Capabilities

- （无：本次为对现有能力的修复，不引入全新能力域）

### Modified Capabilities

- `dashboard`: 动态路由（`/home` 个人主页）注册时机由「点击时守卫懒注册」改为「应用启动时按登录态预注册 + 守卫兜底」，保证登录用户点击任一 `/home/*` 入口均能正常跳转，不再因重复导航短路而静默失败。
- `public-browse`: 顶栏登录态入口（头像、写文章加号、消息）与头像下拉菜单（我的主页/我的关注/我的收藏）的跳转契约不变，但**修复其跳转目标动态路由未注册导致点击无反应**的行为缺陷。

## Impact

- **前端**：`vue-web-ui/src/router/index.ts`（注册时机、守卫、`lazyServiceView` 兜底）、`vue-web-ui/src/main.ts`（启动预注册动态路由）、`vue-web-ui/src/store/user.ts`（`fetchMenus` 失败降级，如需）。
- **数据库脚本**：`script/sql/mysql/04-sca-system-tables.sql`（`system_menu.component` 增补 `UPDATE` 语句、`DELETE` 旧菜单行 2114/3006/3007 的幂等重放）。
- **运行中数据库**：手动重放 `04-sca-system-tables.sql` 修正 `component` 列与清理旧行（由人工/运维执行，不入代码）。
- **文档**：`openspec/specs/dashboard`、`openspec/specs/public-browse` 需求同步更新。

## Non-goals

- 不改变登录/认证逻辑、菜单数据模型（`menu_type` 枚举、`path` 前缀 `/home/*`）与菜单接口契约。
- 不处理菜单名称中文乱码的历史问题（已验证当前接口返回正常 UTF-8，非本次范围）。
- 不新增或删除任何页面/菜单项能力，仅修复跳转与组件路径映射。
- 不迁移 `/messages` 等独立布局页路径。