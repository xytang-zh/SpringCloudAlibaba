## Why

当前顶栏（CSDN 风格）排版细节与首页工具条布局不符合预期：搜索框两侧间距未按「logo 50px / 图标 20px」规范、最新/最热排序与"文章"文本位置不理想；同时用户中心视图仍沿用 `dashboard/*` 目录与 `dashboard/Profile` 式 component 字段，词义冗余且与「个人主页 /home」语义不一致，需要整体重构为按业务域分组的规范结构。

## What Changes

- **顶栏布局规范**：搜索框居中；左侧 logo 与搜索框间距 50px；右侧图标区与搜索框间距 20px（NavBar.vue 间距调整）。
- **首页工具条调整**：最新/最热排序自右侧移至左侧；去除工具条 "文章" 文本（Home.vue）。
- **写文章入口确认**：点击顶栏加号跳转博客文章撰写页（`/home/write`，未登录先登录并携带 redirect），保持现有行为。
- **头像入口确认**：点击头像直达个人主页（`/home`，重定向 `/home/profile`）；下拉菜单「我的主页 / 我的关注 / 我的收藏」跳转对应 `/home/*` 页面。
- **退出刷新**：点击「退出」调用登出接口清理登录态后整页刷新（`window.location.href = '/'`），NavBar 与 DashboardLayout 行为统一。
- **菜单与视图结构重构（BREAKING）**：菜单表 `system_menu.component` 由 `dashboard/Profile` 改为业务域路径（如 `home/Profile`、`article/Write`、`system/UserList`）；前端 `views/dashboard/*.vue` 迁移至业务域目录（`home/`、`article/`、`comment/`、`system/`、`stats/`、`monitor/`）；`path` 保持 `/home/*` 简洁风格不变；动态路由懒加载契约同步调整（`router/index.ts` 的 `lazyDashboardView`）。

## Capabilities

### New Capabilities

- （无：本次为对现有能力的修改，不引入全新能力域）

### Modified Capabilities

- `dashboard`: 用户中心视图从 `dashboard/*` 目录重构为按业务域分组（home/article/comment/system/stats/monitor），菜单表 component 字段同步更新为业务域路径，去除 dashboard 命名；path 保持 `/home/*`。
- `public-browse`: 顶栏布局改为搜索框居中（logo↔搜索框 50px、搜索框↔图标 20px）；首页工具条最新/最热移至左侧并去除"文章"文本；写文章加号跳转撰写页。
- `user-avatar-dropdown`: 退出登录后整页刷新（而非仅 SPA 导航回首页）。

## Non-goals

- 不改变菜单表 `path` 字段值（保持 `/home/*` 简洁风格，用户已确认）。
- 不新增/删除任何菜单项与页面能力，仅迁移文件位置与调整布局间距。
- 不改动后端接口、权限模型与 `system_menu` 之外的任何表结构。
- 不处理顶栏图标数量增减（加号/消息/头像保持现状）。

## Impact

- **前端**：`vue-web-ui/src/components/NavBar.vue`、`vue-web-ui/src/views/Home.vue`、`vue-web-ui/src/layouts/DashboardLayout.vue`、`vue-web-ui/src/views/dashboard/*`（迁移目录）、`vue-web-ui/src/router/index.ts`（`lazyDashboardView` 与视图 glob）、`vue-web-ui/src/constants/routes.ts`（如需）。
- **数据库脚本**：`script/sql/mysql/04-sca-system-tables.sql`（`system_menu.component` 字段值更新，含增量迁移 UPDATE）。
- **后端**：`spring-cloud-system` 菜单服务无需改动（component 字段纯透传），仅在数据脚本层面更新。