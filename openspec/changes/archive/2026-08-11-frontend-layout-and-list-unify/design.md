## Context

见 proposal.md — Why。现状关键点：

- **列表组件割裂**：`Favorites.vue`/`Likes.vue` 用独立简单卡片，`History.vue` 用简单列表行；首页 `ArticleCard.vue` 已封装「作者区/标题区/互动区」与点赞收藏乐观更新，是统一的文章卡片。
- **浏览历史数据不足**：`BrowseHistoryServiceImpl.page` 直接返回 Mongo 文档 `ArticleBrowseHistory`（仅 userId/articleId/articleTitle/authorId/browseDate/browseTime/createTime），无浏览量/点赞/收藏/评论/摘要/发布时间。
- **用户查询参数单一**：`UserPageQuery` 仅有 `keyword`/`roleId`/`status`；`UserServiceImpl.page` 用 `wrapper.like(username, kw).or().like(nickname, kw)` 顶层 OR，扩多条件时需用 `nested()` 分组。
- **布局为整页滚动**：`DashboardLayout` 为 `min-h-screen flex flex-col`，左侧 `aside` 与 `main` 均随整页滚动，未独立隔离；`NavBar` 左侧汉堡（`showSidebarToggle`）控制 `useLayoutStore.sidebarCollapsed` 折叠。
- **面包屑无实现**：菜单树（`userStore.menus`，DIRECTORY→MENU 两级）已可供推导，但右侧内容区无面包屑组件。

## Goals / Non-Goals

**Goals:**
- 收藏/点赞/浏览历史三页复用 `ArticleCard`，与首页视觉一致，最小改动当前各页分页/加载机制
- 浏览历史接口返回完整文章数据，前端类型 `BrowseHistoryVO` 同步扩展
- `DashboardLayout` 三段式固定布局 + 左右独立滚动 + 内容区顶部两级面包屑
- 移除汉堡折叠，顶栏搜索框真实水平居中
- 用户管理页表格化 + 账号/昵称/状态查询表单，后端新增独立查询参数

**Non-Goals:**
- 不改公开页单栏布局（无左侧菜单），仅顶栏全局调整对其生效
- 不改变各列表页现有加载机制（收藏/点赞分页、历史加载更多保留）
- 不改用户管理操作能力（仅保留「踢下线」）
- 不引入新依赖、不改动设计 token（`frontend-ui-redesign` 范围）

## Decisions

### 1. 浏览历史接口增强：新增 VO + 批量补全文章字段

- **方案**：新增 blog 服务 `vo/BrowseHistoryVO`（含 `articleId/articleTitle/authorId/browseTime` + `summary/publishTime/views/likes/favorites/comments`）。`BrowseHistoryServiceImpl.page` 改为：Mongo 分页查记录 → 收集 articleId 批量 `articleMapper.selectBatchIds` 查 MySQL `t_article` → 组装 VO 返回。`BrowseHistoryController.page` 返回类型改为 `PageResult<BrowseHistoryVO>`。
- **理由**：Mongo 文档保持轻量（只存快照字段），文章统计从权威源 MySQL 实时读取，避免冗余与过期；批量查询避免 N+1。
- **替代**：Mongo upsert 时冗余存全部文章字段 — 统计会随点赞变化过期，且每次浏览都写大文档；否决。
- **前端类型**：`BrowseHistoryVO` 增加 `summary?/publishTime?/views/likes/favorites/comments` 字段，与 `ArticleVO` 对齐。

### 2. ArticleCard 兼容浏览时间：可选 prop `browseTime`

- **方案**：给 `ArticleCard` 增加可选 prop `browseTime?: string`，非空时在互动区时间旁渲染「浏览于 {browseTime}」（右侧或时间旁，`TimeOutline` 图标同款）。收藏/点赞页不传，历史页传入。
- **理由**：最小侵入，不破坏首页现有调用；历史页卡片与首页完全同构，仅多一行时间注记。
- **替代**：新建 `HistoryArticleCard` 子组件 — 与 ArticleCard 重复度高，维护成本高；否决。

### 3. 三段式固定布局与面包屑

- **方案**：`DashboardLayout` 改为 `h-screen overflow-hidden flex flex-col`：`NavBar`（`shrink-0`）、主体 `flex flex-1 min-h-0`、`aside`（`w-52 shrink-0 overflow-y-auto`，固定显示）、`main`（`flex-1 min-w-0 overflow-y-auto p-6`）。`main` 顶部渲染面包屑，再 `<router-view />`。
- **面包屑组件**：新增 `components/BreadcrumbBar.vue`，从 `userStore.menus` 树 DFS 匹配 `node.path === route.path` 的 MENU 节点，取其 `menuName` 与父 DIRECTORY 的 `menuName`，用 `n-breadcrumb` 渲染「目录 / 菜单」；未命中（未知路由）不渲染。所有 `/home` 子路由（含 profile/password）经 `DashboardLayout` 统一获得。
- **理由**：面包屑数据源天然来自菜单树，与左侧菜单同源，避免硬编码；无新增路由 meta。
- **替代**：路由 meta 增加 `crumb` 字段 — 需改后端菜单数据与动态路由，成本高且易与菜单树漂移；否决。

### 4. 移除汉堡与折叠，搜索框居中

- **方案**：`NavBar` 删除 `showSidebarToggle`/汉堡按钮/`toggleSidebar`；`DashboardLayout` 删除 `collapsed` 逻辑；删除 `store/layout.ts` 及其全部引用（grep 确认仅 NavBar/DashboardLayout 使用）。搜索框容器改为 `grid grid-cols-[1fr_auto_1fr]`：左列 `justify-self-start` 放 Blog logo，右列 `justify-self-end` 放图标/头像区，中列放 `max-w-md` 搜索框 —— 三列对称使搜索框在整页真实水平居中；公开页与个人主页共用同一 `NavBar`，行为一致。
- **理由**：grid 三列让左右各占 1fr，搜索框几何居中，不再依赖左右内容宽度差。
- **替代**：`absolute left-1/2 -translate-x-1/2` — 需处理极端宽度下与左右元素的遮挡；grid 更稳。

### 5. 用户管理表格与独立查询参数

- **方案**：后端 `UserPageQuery` 增加 `username`、`nickname` 字段；`UserServiceImpl.page` 用 `wrapper.nested()` 分组（`username`/`nickname` 各 `like`，`keyword` 兼容分支 `and(w -> w.like(username).or().like(nickname))`），与既有 `status`/`roleId` AND 组合。前端 `UserList.vue` 重构为 `n-data-table` + 行内 `n-form`（inline）查询表单（账号输入、昵称输入、状态下拉、查询/重置），表格列：账号/昵称/角色(`roleCode`)/状态/最近登录(`lastLoginTime`)/创建时间(`createTime`)/操作（踢下线），底部 `n-pagination`。
- **理由**：表格化是管理页标准形态；独立账号/昵称参数支持精确的组合查询，`keyword` 保留向后兼容。
- **替代**：继续用 `keyword` 单框同时模糊两字段 — 无法满足「姓名和账号独立模糊查询」；否决。

## Risks / Trade-offs

- [浏览历史接口返回结构变化（BREAKING）] → 前端 `BrowseHistoryVO` 类型与 `History.vue` 同步更新；后端新增字段不影响既有消费方（仅历史页消费）。
- [删除 `useLayoutStore` 影响面] → 实施前 grep 全量引用确认无其他消费方；保守起见可保留 store 空壳，但按「删除未使用代码」原则直接移除。
- [grid 三列搜索框在窄屏下挤压] → 设置中列 `min-w-0`、搜索框 `max-w-md`，左右列 `shrink-0`；窄屏可接受（公开页现状已如此）。
- [面包屑匹配失败] → 未知/未下发路径不渲染面包屑，不阻断导航（空态兜底）。

## Open Questions

- 无。四点关键歧义（面包屑范围、历史数据来源、用户表格范围、折叠处理）已与用户确认。