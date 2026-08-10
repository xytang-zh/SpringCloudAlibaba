# 前端布局统一与列表一致性

## Why

前端列表组件割裂：收藏/点赞/浏览历史页用独立简单卡片/列表，与首页 `ArticleCard` 视觉不一致；浏览历史接口仅返回标题/作者/浏览时间，缺少阅读量/点赞/收藏/评论等互动统计，无法复用首页卡片。用户管理页为卡片列表 + 单关键字搜索，查询能力弱。个人主页布局为整页一起滚动，左侧菜单与右侧内容未隔离；顶栏左侧汉堡图标已无必要，搜索框未真正水平居中；右侧内容区缺少面包屑导航，用户定位困难。

## What Changes

- **列表组件统一**：我的收藏/我的点赞/浏览历史页面复用首页 `ArticleCard` 组件，视觉与交互与首页完全一致；浏览历史卡片额外展示最近浏览时间（`browseTime`）。
- **浏览历史接口增强（BREAKING）**：`GET /api/article/browse-history` 每条记录除文章 ID/标题/作者/最近浏览时间外，补充返回摘要、发布时间、浏览量、点赞数、收藏数、评论数，供前端 ArticleCard 完整渲染。
- **用户管理改为表格**：用户管理页由卡片列表改为 `n-data-table` 表格；表格上方为查询表单（账号模糊 + 昵称模糊 + 状态过滤）；后端 `GET /api/system/users` 新增 `username`、`nickname` 独立模糊查询参数（保留原 `keyword` 兼容）。
- **个人主页三段式固定布局**：`DashboardLayout` 改为「顶栏 / 左侧菜单 / 右侧内容」三段式，左右区域独立垂直滚动（不再整页滚动）；右侧内容区左上角展示面包屑（目录/菜单两级，如「基础/个人资料」「内容管理/我的收藏」），由菜单树推导。
- **移除汉堡与折叠**：删除顶栏左侧汉堡图标与侧栏折叠能力（`useLayoutStore.sidebarCollapsed` 移除），左侧菜单固定显示。
- **搜索框居中**：移除汉堡后，顶栏搜索框在整页水平居中（配合 `public-browse` 既有「搜索框水平居中」要求）。

## Capabilities

### New Capabilities

- `home-layout-breadcrumb`: 个人主页三段式固定布局（顶栏/左侧菜单/右侧内容分离、左右独立垂直滚动）、右侧内容左上角两级面包屑（目录/菜单）、移除汉堡折叠、顶栏搜索框水平居中。
- `admin-user-table`: 用户管理页表格化展示与查询表单（账号/昵称模糊 + 状态过滤），后端用户分页接口新增 `username`/`nickname` 独立查询参数。

### Modified Capabilities

- `browse-history`: 浏览历史分页查询返回记录补充完整文章数据（摘要/发布时间/浏览量/点赞数/收藏数/评论数），保持最近浏览时间字段。

## Impact

- 前端 `vue-web-ui/src/`：
  - `layouts/DashboardLayout.vue`：三段式固定布局、左右独立滚动、面包屑渲染
  - `components/NavBar.vue`：移除汉堡按钮、搜索框居中
  - `components/SideMenu.vue`、`layouts/DefaultLayout.vue`：配合折叠移除
  - `store/layout.ts`：删除折叠状态（或清理引用）
  - `components/ArticleCard.vue`：新增可选「最近浏览时间」展示位
  - `views/home/Favorites.vue`、`views/home/Likes.vue`、`views/home/History.vue`：复用 ArticleCard
  - `views/system/UserList.vue`：表格 + 查询表单
  - `packages/api/src/services/{article,browseHistory,user}.ts`、`packages/types/src/{blog,social,system}.ts`：类型与入参扩展
- 后端：
  - `spring-cloud-blog`：`BrowseHistoryController`/`BrowseHistoryServiceImpl`（分页返回完整文章数据）
  - `spring-cloud-system`：`UserPageQuery`/`UserServiceImpl`（新增 `username`/`nickname` 查询参数）
- 依赖：无新增依赖；`useLayoutStore` 折叠字段移除后需清理引用。

## Non-goals

- 不改公开页（首页/搜索/文章详情/作者主页/消息）的左侧菜单：它们为单栏布局，不引入左侧菜单，仅顶栏全局调整（移除汉堡、搜索居中）对其生效。
- 不改变用户管理页操作能力：保持「踢下线」操作，不新增编辑/启停用/重置密码/删除。
- 不处理「我的收藏/我的点赞」的收藏时间/点赞时间展示（后端返回 `ArticleVO` 无该字段，保持现状）。
- 不新增后端接口，仅增强既有接口的返回字段与查询参数。
- 视觉设计 token 体系（色板/圆角/阴影统一）属 `frontend-ui-redesign` 变更范围，本变更不涉及。