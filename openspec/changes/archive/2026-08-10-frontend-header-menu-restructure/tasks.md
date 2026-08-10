## 1. 视图文件迁移（按业务域分组）

- [x] 1.1 迁移个人中心直达域：`vue-web-ui/src/views/dashboard/` 下 `Profile.vue`、`Password.vue`、`Follows.vue`、`Favorites.vue`、`Likes.vue`、`BrowseHistory.vue` → `vue-web-ui/src/views/home/`（`git mv`，`BrowseHistory.vue` 改名 `History.vue`）
- [x] 1.2 迁移文章域：`MyArticles.vue`、`Drafts.vue`、`Write.vue` → `vue-web-ui/src/views/article/`（`git mv`）
- [x] 1.3 迁移评论域：`MyComments.vue`、`CommentManage.vue` → `vue-web-ui/src/views/comment/`（`CommentManage.vue` 改名 `Manage.vue`，包含文件内组件/注释 name 同步）
- [x] 1.4 迁移系统/统计/监控域：`UserList.vue` → `vue-web-ui/src/views/system/`；`Stats.vue` → `views/stats/`；`Monitor.vue` → `views/monitor/`（`git mv`）
- [x] 1.5 删除空目录：迁移后移除 `vue-web-ui/src/views/dashboard/`，验收：`ls vue-web-ui/src/views/dashboard` 报不存在

## 2. 顶栏与首页布局

- [x] 2.1 `vue-web-ui/src/components/NavBar.vue`：logo 按钮加 `mr-[50px]`、右侧 `.nav-actions` 区加 `ml-[20px]`（搜索框容器保持 `flex-1 max-w-md` 居中），删除外层 `gap-3`
- [x] 2.2 `vue-web-ui/src/components/NavBar.vue`：`handleLogout` 改为 `userStore.logout()` 后 `window.location.href = '/'`（整页刷新），更新文件头注释
- [x] 2.3 `vue-web-ui/src/views/Home.vue`：工具条改为左对齐，移除 `<h2>文章</h2>`，`n-radio-group`（最新/最热）置于左侧，删除右侧占位
- [x] 2.4 `vue-web-ui/src/layouts/DashboardLayout.vue`：`handleLogout` 统一为 `userStore.logout()` + `window.location.href = '/'`

## 3. 路由与菜单契约

- [x] 3.1 `vue-web-ui/src/router/index.ts`：`dashboardViews` 的 `import.meta.glob('../views/dashboard/*.vue')` 改为 `import.meta.glob('../views/**/*.vue')`，回退组件由 `@/views/dashboard/Profile.vue` 改为 `@/views/home/Profile.vue`
- [x] 3.2 `vue-web-ui/src/router/index.ts`：更新该文件内 `dashboard/Profile` 注释为业务域路径示例（如 `home/Profile`）
- [x] 3.3 `script/sql/mysql/04-sca-system-tables.sql`：14 行 MENU 菜单 INSERT 的 component 值改为业务域路径（见 design.md D1 映射），第 182 行 UPDATE 同步为 `comment/Manage`（id=2115）
- [x] 3.4 `script/sql/mysql/04-sca-system-tables.sql`：文件头注释中将 `dashboard/*` 说明更新为业务域路径说明

## 4. 注释一致性同步

- [x] 4.1 `vue-web-ui/packages/types/src/system.ts`：`MenuVO.component` 字段注释 `dashboard/Profile` → `home/Profile` 示例
- [x] 4.2 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/.../Menu.java`：`component` 字段 Javadoc `dashboard/Profile` → `home/Profile` 示例

## 5. 验证

- [x] 5.1 全局 grep 无 dashboard 残留：`grep -rn "views/dashboard\|dashboard/" vue-web-ui/src script/sql/mysql/04-sca-system-tables.sql`（允许匹配 openspec 文档目录）
- [x] 5.2 前端类型检查通过：`cd vue-web-ui && pnpm typecheck`；`pnpm build` 无报错
- [x] 5.3 浏览器验证：顶栏间距（logo↔搜索 50px、搜索↔图标 20px）、首页最新/最热在左侧且无"文章"文本、加号跳 `/home/write`、头像跳 `/home/profile`、下拉菜单三项跳转、退出后整页刷新回首页