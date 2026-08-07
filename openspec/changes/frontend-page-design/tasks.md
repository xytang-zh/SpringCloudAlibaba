## 1. 公共组件与基础设施

- [ ] 1.1 新增 `src/constants/menu.ts`：定义公开菜单（首页/订阅/关注/收藏/历史）与个人主页菜单（两级分组）数据，含 key/label/icon/path/group/roles
- [ ] 1.2 新增 `src/store/layout.ts`（useLayoutStore）：`sidebarCollapsed` 状态与 toggle
- [ ] 1.3 新增 `src/hooks/useInfiniteScroll.ts`：封装无限滚动组合式函数（fetcher/pageSize/list/loading/hasMore/loadMore/reset）
- [ ] 1.4 重构 `src/components/NavBar.vue`：CSDN 风格顶栏（汉堡/Blog/搜索/Add/Alert/Chat/头像），接入 useLayoutStore
- [ ] 1.5 新增 `src/components/SideMenu.vue`：通用左侧菜单组件（props 驱动菜单数据 + 折叠态）
- [ ] 1.6 新增 `src/components/ArticleCard.vue`：CSDN 风格文章卡片 + 分区点击（作者/标题/点赞/收藏）
- [ ] 1.7 新增/抽取 `src/components/ColumnCard.vue`：专栏卡片

验收：`pnpm typecheck && pnpm lint` 通过

## 2. 公开布局与页面

- [ ] 2.1 重构 `src/layouts/PublicLayout.vue`：接入 NavBar + SideMenu（公开菜单）+ 内容区两栏布局
- [ ] 2.2 重构 `src/views/Home.vue`：卡片流 + 无限滚动 + 排序 switch，移除旧分页器
- [ ] 2.3 新增 `src/views/Subscriptions.vue`：订阅页（Tab：订阅专栏/专栏文章 + 未登录引导）
- [ ] 2.4 新增 `src/views/Follows.vue`：关注页（关注 Feed + 未登录引导）
- [ ] 2.5 新增 `src/views/Favorites.vue`：收藏页（收藏文章列表 + 未登录引导）
- [ ] 2.6 新增 `src/views/History.vue`：历史占位页
- [ ] 2.7 重构 `src/views/Search.vue`：两栏布局 + 搜索结果卡片流

验收：浏览器访问 `/`、`/subscriptions`、`/follows`、`/favorites`、`/history`、`/search`，布局与交互符合设计

## 3. 独立布局页

- [ ] 3.1 新增 `src/views/users/AuthorProfile.vue`：作者主页（信息卡 + 公开文章列表 + 关注按钮）
- [ ] 3.2 新增 `src/views/Messages.vue`：消息通知占位页
- [ ] 3.3 新增 `src/views/Chats.vue`：私信/聊天占位页

验收：`pnpm typecheck` 通过；作者主页可进入

## 4. 个人主页重构

- [ ] 4.1 重构 `src/layouts/DashboardLayout.vue`：两栏布局 + 个人主页分组菜单（用 SideMenu）
- [ ] 4.2 改造 `src/views/dashboard/Profile.vue`：个人资料（头像上传 + 昵称/性别/简介/出生日期可编辑，用户 ID 只读）
- [ ] 4.3 新增 `src/views/dashboard/BrowseHistory.vue`：浏览历史占位页
- [ ] 4.4 改造 `src/views/dashboard/Answers.vue` 为「我的评论」；新增「我的订阅」页
- [ ] 4.5 改造 `src/views/dashboard/ArticleAudit.vue` 为「文章管理」（审核 + 设精品 + 隐藏）
- [ ] 4.6 改造 `src/views/dashboard/Stats.vue` 为「数据统计」（用户数/在线数/新增文章数，默认当天）
- [ ] 4.7 新增 `src/views/dashboard/Monitor.vue`：服务器监控（CPU/内存/线程，接口约定，缺失占位）
- [ ] 4.8 `src/views/dashboard/UserList.vue` 增加踢人下线操作

验收：`pnpm typecheck && pnpm lint` 通过；登录后各菜单可达

## 5. 路由与守卫

- [ ] 5.1 重构 `src/router/index.ts`：按设计路由表更新公开/个人主页/管理路由，新增 meta.roles
- [ ] 5.2 调整路由守卫：公开菜单页游客可达，/dashboard 需登录，管理路由角色校验

验收：`pnpm typecheck` 通过；未登录/登录/管理角色访问各路由行为正确

## 6. 验证与回归

- [ ] 6.1 全量回归：登录/注册、公开浏览、详情三栏、个人主页、管理页
- [ ] 6.2 `pnpm build` 构建通过，浏览器手动走查各页面交互