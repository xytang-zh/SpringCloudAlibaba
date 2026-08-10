## 1. 后端：浏览历史接口增强

- [x] 1.1 在 `spring-cloud-blog` 新增 `vo/BrowseHistoryVO`（含 `articleId/articleTitle/authorId/browseTime` + `summary/publishTime/views/likes/favorites/comments`，字段带 `@Schema` 注解）
- [x] 1.2 修改 `BrowseHistoryServiceImpl.page`：Mongo 分页查记录后，收集 articleId 批量 `articleMapper.selectBatchIds` 查 `t_article`，组装 `BrowseHistoryVO` 返回
- [x] 1.3 修改 `BrowseHistoryController.page` 返回类型为 `PageResult<BrowseHistoryVO>`（`@Operation` 摘要同步更新）
- [x] 1.4 编译验证：`mvn compile -pl spring-cloud-services/spring-cloud-blog -am`（checkstyle 通过）

## 2. 后端：用户分页独立查询参数

- [x] 2.1 在 `UserPageQuery` 增加 `username`、`nickname` 字段（String，注释标明模糊匹配）
- [x] 2.2 修改 `UserServiceImpl.page`：`username`/`nickname` 各 `like`，`keyword` 用 `nested()` 分组兼容（与 `status`/`roleId` 保持 AND 组合）
- [x] 2.3 编译验证：`mvn compile -pl spring-cloud-services/spring-cloud-system -am`（checkstyle 通过）

## 3. 前端：类型与 API 同步

- [x] 3.1 `packages/types/src/social.ts` 扩展 `BrowseHistoryVO`（新增 `summary?/publishTime?/views/likes/favorites/comments`）
- [x] 3.2 `packages/types/src/system.ts` 扩展 `UserPageQuery`（新增 `username?`、`nickname?`）
- [x] 3.3 `packages/api` 的 `browseHistory.pageBrowseHistory` 与 `user.pageUsers` 透传新参数（类型随 `@sca/types` 更新）

## 4. 前端：列表组件统一

- [x] 4.1 `ArticleCard.vue` 增加可选 prop `browseTime?: string`，非空时在互动区时间旁渲染「浏览于 {browseTime}」
- [x] 4.2 `views/home/Favorites.vue` 列表项替换为 `ArticleCard`（移除自绘卡片，保留分页）
- [x] 4.3 `views/home/Likes.vue` 列表项替换为 `ArticleCard`（移除自绘卡片，保留分页）
- [x] 4.4 `views/home/History.vue` 列表项替换为 `ArticleCard` 并传入 `:browse-time="item.browseTime"`（保留加载更多/分页机制）

## 5. 前端：三段式布局与面包屑

- [x] 5.1 `DashboardLayout.vue` 改为 `h-screen overflow-hidden flex flex-col`：`NavBar` shrink-0、主体 `flex flex-1 min-h-0`、`aside`（`w-52 shrink-0 overflow-y-auto` 固定显示）、`main`（`flex-1 min-w-0 overflow-y-auto p-6`）
- [x] 5.2 新增 `components/BreadcrumbBar.vue`：从 `userStore.menus` 树 DFS 匹配 `route.path` 对应的 MENU 与其父 DIRECTORY，渲染 `n-breadcrumb`「目录 / 菜单」；未命中不渲染
- [x] 5.3 `DashboardLayout` 的 `main` 顶部渲染 `BreadcrumbBar`，再 `<router-view />`

## 6. 前端：移除汉堡折叠与搜索框居中

- [x] 6.1 `NavBar.vue` 删除 `showSidebarToggle`/汉堡按钮/`toggleSidebar` 及 `useLayoutStore` 引用
- [x] 6.2 删除 `store/layout.ts` 及其余引用（grep 确认无其他消费方）
- [x] 6.3 `NavBar.vue` 搜索框改为 `grid grid-cols-[1fr_auto_1fr]` 三列居中：左列 Blog logo、中列搜索框（`max-w-md`）、右列图标/头像区

## 7. 前端：用户管理表格

- [x] 7.1 `views/system/UserList.vue` 重构为 `n-data-table`：列=账号/昵称/角色(`roleCode`)/状态/最近登录(`lastLoginTime`)/创建时间(`createTime`)/操作（踢下线），底部 `n-pagination`
- [x] 7.2 表格上方新增 inline 查询表单（账号输入 + 昵称输入 + 状态下拉 + 查询/重置），查询重置页码并调用 `pageUsers({ username, nickname, status })`

## 8. 验证

- [x] 8.1 `pnpm typecheck` 通过
- [x] 8.2 `pnpm build` 通过
- [x] 8.3 浏览器走查：收藏/点赞/历史页卡片与首页一致、历史页显示浏览时间；用户管理表格与查询；个人主页三段式独立滚动、各页面包屑（含个人资料/修改密码）、顶栏无汉堡、搜索框居中
  - [x] 8.3a 前端 UI 走查通过：顶栏无汉堡、三段式布局、面包屑（个人资料/收藏/历史/用户管理）、用户表格+查询表单、前端正确发送 username 参数
  - [x] 8.3b 后端运行验证通过：浏览历史接口返回完整文章数据（字符串 ID + 互动统计）；用户 `username=ali`/`nickname=Alice` 模糊查询仅返回 alice01；历史/收藏/点赞页 ArticleCard 渲染正常、历史页显示「浏览于」时间