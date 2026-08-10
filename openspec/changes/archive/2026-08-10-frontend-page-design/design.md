## Context

现有前端为「知乎风格」布局（顶栏 Tab：关注/最新/热门/专栏 + 无左侧菜单），与用户期望的「CSDN 风格」布局不符。用户已在 `页面和菜单结构.md` 描述目标布局，并经多轮确认确定了以下设计基线：

- 全面替换为 CSDN 风格：顶栏 = 汉堡图标 + Blog 文本 + 搜索框 + Add/Alert/Chat 图标 + 头像；主体 = 左侧菜单 + 右侧内容两栏。
- 公开左侧菜单仅 首页/订阅/关注/收藏/历史 5 项；文章详情页保持三栏，搜索页复用两栏。
- 首页 = CSDN 风格卡片流 + 无限滚动 + 分区点击；卡片保留时间与评论数。
- 未登录访问 关注/收藏/订阅/历史 → 空态 + 登录引导。
- 历史本次仅占位；登录后个人主页复用两栏布局，菜单两级分组。
- 行为契约见 `specs/`，本设计只讲实现方式与页面结构。

## Goals / Non-Goals

**Goals:**
- 给出可直接照写的页面结构设计：每个页面、菜单、按钮、组件的布局与交互。
- 明确路由表、组件拆分、菜单数据定义，方便改写代码时照搬。
- 复用现有能力（articleApi/userApi/commentApi、Naive UI、UnoCSS、@sca/api），减少重复实现。

**Non-Goals:**
- 浏览历史后端记录、消息/私信后端能力、统计/监控后端数据采集（本次仅前端结构，接口缺失时占位）。
- 后端代码改动。

## 决策

### 决策 1：两套布局 Layout 复用

- 公开页（PublicLayout）：顶栏 + 左侧菜单 + 内容区 + 页脚，供 首页/订阅/关注/收藏/历史/搜索 使用。
- 个人主页（DashboardLayout）：顶栏 + 左侧菜单 + 内容区（无页脚或简化），供登录后使用。
- 详情页（DetailLayout）：顶栏 + 内容主体三栏，独立于两套菜单布局。
- 理由：公开左侧菜单（5 项）与个人主页菜单（分组多级）结构不同，拆两套避免一套塞两种逻辑；顶栏组件（NavBar）抽公共组件复用。
- 替代方案：单 Layout 按登录态切换菜单 → 被否，公开菜单页与个人主页页面集合几乎不重叠，拆开更清晰。

### 决策 2：菜单数据驱动渲染

- 左侧菜单由常量数组（`src/constants/menu.ts`）定义：`{ key, label, icon, path, group?, roles? }`，公开菜单与个人主页菜单各一份。
- 理由：菜单项集中定义，新增/权限过滤/动态高亮都基于数据，避免在每个页面硬编码导航。
- 替代方案：后端 `/api/system/menu/routes` 动态下发 → 被否，本项目菜单结构相对固定，前端静态定义 + 角色过滤足够，减少后端往返。

### 决策 3：卡片分区点击事件

- `ArticleCard.vue` 用事件委托 + `@click.stop` 实现分区分流：作者区（stop + 跳作者主页）、标题/内容区（跳详情新标签页）、点赞/收藏按钮（stop + 调接口乐观更新）。
- 理由：整卡可点但不同区域行为不同，事件委托避免为每张卡挂多个跨域监听，性能好且语义清晰。
- 替代方案：整卡一个 click 按坐标判断 → 被否，可读性差；用 stop 明确分工更稳。

### 决策 4：无限滚动用组合式函数

- 封装 `useInfiniteScroll(fetcher, { pageSize })`：监听滚动容器接近底部 → 加载下一页 → 追加到列表；返回 `{ list, loading, hasMore, loadMore }`。
- 理由：首页/关注/收藏/订阅页共用滚动加载，抽公共 hook 一处维护。
- 替代方案：每页各写滚动逻辑 → 被否，重复代码；对外暴露 `hasMore` 便于显示「加载中...」与「没有更多了」。

### 决策 5：图标用 @vicons/ionicons5

- 顶栏图标：`TextAlignJustify`（汉堡）、`Add`、`Alert`（铃铛）、`ChatbubbleEllipses`（私信）；菜单图标用 ionicons 对应项。
- 理由：现有依赖 `@vicons/ionicons5`，无需新增图标库；xicons 图标名与 ionicons 对应（`TextAlignJustify24Filled` 对应 ionicons5 的 `TextAlignJustify`）。
- 风险：xicons convene 系列全名与 ionicons5 命名略有差异，实现时按 vite 自动导入的可用图标核对。

### 决策 6：个人主页菜单调整（用户在确认中授权调整）

对用户提供的菜单清单做如下调整：

| 用户原描述 | 调整后 | 理由 |
|-----------|--------|------|
| 内容管理/文章管理（含写文章） | 内容管理/我的文章 + 页内「写文章」按钮 | 「文章管理」与系统管理/文章管理重名易混淆，改名「我的文章」；写文章入口保留顶栏 Add 与页内按钮 |
| 内容管理/评论管理 | 合并进 内容管理/我的评论；审核能力归 系统管理/评论管理 | 用户「我的评论」与「评论管理」语义重复；管理员审核归系统管理分组 |
| （用户未列） | 内容管理/草稿箱 | 现有 Drafts 已实现，补齐避免功能丢失 |
| 内容管理/我的关注 | 内容管理/我的关注 | 保留（对应公开「关注」页的登录态完整版） |
| （用户未列） | 内容管理/浏览历史 | 用户第 4 轮提到「浏览历史」，归入内容管理分组 |
| 系统管理/用户管理、文章管理 | 系统管理/用户管理、文章管理、评论管理 | 评论审核原 ArticleAudit/CommentAudit 归入系统管理分组 |
| 统计 | 数据统计 | 用户数/在线数/新增文章数，默认当天，ECharts 图表 |
| 服务器监控 | 服务器监控 | 新增；CPU/内存/线程数，前端结构先行，接口缺失占位 |
| 现有「回答」(Answers) | 从菜单移除 | 博客项目无问答模块，避免冗余入口 |

## 整体布局架构

```
┌───────────────────────────────────────────────────────────────┐
│ 顶栏 NavBar（sticky，全站统一）                                  │
│ [汉堡] [Blog] [  搜索框  ] [Add] [Alert] [Chat] [头像/登录]      │
├───────────┬───────────────────────────────────────────────────┤
│ 左侧菜单   │ 右侧内容区 <router-view>                             │
│ (SideMenu)│                                                   │
│ 首页       │   （首页/订阅/关注/收藏/历史/搜索 在此渲染）           │
│ 订阅       │                                                   │
│ 关注       │                                                   │
│ 收藏       │                                                   │
│ 历史       │                                                   │
├───────────┴───────────────────────────────────────────────────┤
│ 页脚（仅公开布局）                                               │
└───────────────────────────────────────────────────────────────┘
```

## 一、顶栏 NavBar（重构 `src/components/NavBar.vue`，全站统一）

| 元素 | 图标/样式 | 行为 | 登录态 |
|------|----------|------|--------|
| 汉堡 | `TextAlignJustify` | 折叠/展开左侧菜单（`sidebarCollapsed` 状态） | 始终可用 |
| Blog 文本 | 文字 `Blog`，左侧紧邻汉堡 | 点击回首页 `/` | 始终可用 |
| 搜索框 | `n-input` round clearable | 回车 → `/search?q=keyword` | 始终可用 |
| Add | `Add` | 写文章：已登录 → `/dashboard/write`；未登录 → `/login?redirect=/dashboard/write` | 始终可用 |
| Alert | `Alert`（铃铛） | `/messages` 消息通知页；未登录引导登录 | 始终可用 |
| Chat | `ChatbubbleEllipses` | `/chats` 私信/聊天页；未登录引导登录 | 始终可用 |
| 头像 | `n-avatar` round | 已登录 → `/dashboard`（个人主页）；下拉可选「个人主页/退出」 | 已登录 |
| 登录按钮 | `n-button primary` | 未登录 → `/login` | 未登录 |

- 汉堡折叠状态用 `Pinia`（`useLayoutStore.sidebarCollapsed`）跨页保持，会话内有效。
- 顶栏在公开页、详情页、个人主页共用同一组件，折叠开关仅在两栏布局页生效。

## 二、公开左侧菜单 SideMenu（新增 `src/components/SideMenu.vue`）

菜单数据（`src/constants/menu.ts`）：

| key | 菜单名 | 路由 | 未登录行为 |
|-----|--------|------|-----------|
| home | 首页 | `/` | 展示卡片流 |
| subscriptions | 订阅 | `/subscriptions` | 空态 + 登录引导 |
| follows | 关注 | `/follows` | 空态 + 登录引导 |
| favorites | 收藏 | `/favorites` | 空态 + 登录引导 |
| history | 历史 | `/history` | 空态占位 |

- 激活态由当前路由匹配高亮；折叠时只显示图标（tooltip 显示菜单名）。
- 菜单竖排在左侧固定宽度（约 200px），与内容区同高。

## 三、公开页面设计

### 3.1 首页 Home（重构 `src/views/Home.vue`）

- 布局：两栏（左侧菜单 + 右侧卡片流），右侧工具条 = 标题 + 排序 switch（最新/最热，保留现有能力）。
- 卡片 `ArticleCard.vue`（新增）纵向结构：

```
┌──────────────────────────────────────────────┐
│ [头像] 昵称                         作者区     │
│ 标题（加粗，超链接样式，hover 变蓝）            │
│ 内容摘要（一行，超出省略）                     │
│ [时间] [阅读] [点赞] [收藏] [评论]  互动区     │
└──────────────────────────────────────────────┘
```

| 区域 | 点击行为 |
|------|---------|
| 作者区（头像/昵称） | 跳转作者主页 `/users/{id}`（`@click.stop`） |
| 标题/内容区 | 新标签页 `window.open('/articles/{id}', '_blank')` |
| 点赞按钮 | 直接调 `articleApi.like` 乐观更新，未登录引导登录 |
| 收藏按钮 | 直接调 `articleApi.favorite` 乐观更新，未登录引导登录 |
| 阅读数/时间/评论数 | 仅展示，不响应 |

- 无限滚动：`useInfiniteScroll`，每批 10 条，滚动到底部显示「加载中...」，无更多显示「没有更多了」。
- 空态：`n-empty`。

### 3.2 订阅页 Subscriptions（新增 `src/views/Subscriptions.vue`）

- 左上角 Tab（`n-tabs`）：`订阅专栏 / 专栏文章`。
- 订阅专栏：专栏卡片列表（复用现有 ColumnCard 样式，含 名称/简介/文章数/订阅数）。
- 专栏文章：所订阅专栏下的文章卡片流（复用 ArticleCard）。
- 未登录：空态 + 登录引导。

### 3.3 关注页 Follows（新增 `src/views/Follows.vue`）

- 展示所关注作者的最新文章 Feed（逻辑复用现有 Home 的 follow tab：`userApi.following` + `articleApi.pageArticles(authorIds)`）。
- 未登录：空态 + 登录引导。

### 3.4 收藏页 Favorites（新增 `src/views/Favorites.vue`）

- 展示当前用户收藏的文章卡片流（`articleApi.favorites` 或 userApi 对应接口）。
- 未登录：空态 + 登录引导。

### 3.5 历史页 History（新增 `src/views/History.vue`）

- 占位页：`n-empty` + 「浏览历史功能规划中」。

### 3.6 搜索页 Search（重构 `src/views/Search.vue`）

- 两栏布局（含左侧菜单），右侧展示搜索结果列表（复用 ArticleCard），顶部显示搜索关键词与结果数。
- 复用现有搜索接口（ES 全文检索）。

### 3.7 文章详情页 ArticleDetail（保持现有三栏）

- 不展示公开左侧菜单；保持 目录/内容/评论 三栏与滚动联动（见 `blog-detail-page` spec）。

### 3.8 作者主页 AuthorProfile（新增 `src/views/users/AuthorProfile.vue`）

- 布局：顶栏 + 内容主体（独立，无左侧菜单）。
- 内容：作者信息卡（头像/昵称/简介/关注数/粉丝数/文章数 + 「关注/已关注」按钮）+ 该作者公开文章列表（复用 ArticleCard）。
- 关注按钮：已登录可关注/取消（幂等）；未登录引导登录。

### 3.9 消息通知页 Messages（新增 `src/views/Messages.vue`）

- 布局：顶栏 + 内容主体（独立）。占位页（`n-empty` + 规划中文案），后端消息能力接入待后续。

### 3.10 私信/聊天页 Chats（新增 `src/views/Chats.vue`）

- 布局：顶栏 + 内容主体（独立）。占位页，后端聊天天力接入待后续。

## 四、个人主页（登录后，重构 DashboardLayout）

### 4.1 布局

- 复用「顶栏 + 左侧菜单 + 右侧内容」两栏布局；顶栏 NavBar 不变，头像点击进入 `/dashboard`。
- 左侧菜单为两级分组结构（菜单定义见 `src/constants/menu.ts` 的 `personalMenus`）。

### 4.2 菜单结构（两级分组）

```
个人资料（默认，/dashboard/profile）
修改密码（/dashboard/password）
内容管理（分组）
├── 我的文章（/dashboard/articles）      文章列表 + 页内「写文章」按钮
├── 草稿箱（/dashboard/drafts）
├── 我的收藏（/dashboard/favorites）
├── 我的点赞（/dashboard/likes）
├── 我的评论（/dashboard/comments）
├── 我的关注（/dashboard/follows）
├── 我的订阅（/dashboard/subscriptions）
├── 专栏管理（/dashboard/columns）
└── 浏览历史（/dashboard/history）        占位
系统管理（分组，仅 ADMIN / super_admin）
├── 用户管理（/dashboard/admin/users）    新增/删除用户、踢人下线
├── 文章管理（/dashboard/admin/articles） 设为精品、隐藏、审核
└── 评论管理（/dashboard/admin/comments） 评论审核
数据统计（/dashboard/stats）              用户数/在线数/新增文章数，默认当天，ECharts
服务器监控（/dashboard/monitor）           CPU/内存/线程数，接口缺失占位
```

### 4.3 页面清单与改法

| 页面 | 现有文件 | 改法 |
|------|---------|------|
| 个人资料 | `dashboard/Profile.vue` | 改造：头像上传 + 昵称/性别/简介/出生日期可编辑，用户 ID 只读 |
| 修改密码 | `dashboard/Password.vue` | 基本保留 |
| 我的文章 | `dashboard/MyArticles.vue` | 保留 + 页内「写文章」入口 |
| 草稿箱 | `dashboard/Drafts.vue` | 保留 |
| 我的收藏 | `dashboard/Favorites.vue` | 保留 |
| 我的点赞 | `dashboard/Likes.vue` | 保留 |
| 我的评论 | `dashboard/Answers.vue` | 改名/改造为「我的评论」 |
| 我的关注 | `dashboard/Follows.vue` | Tab 调整为 我关注的人/关注我的人/我订阅的专栏 |
| 我的订阅 | 新增 | 复用 Follows 的订阅 Tab 或独立页 |
| 专栏管理 | `dashboard/Columns.vue` | 保留 |
| 浏览历史 | 新增 | 占位 |
| 用户管理 | `dashboard/UserList.vue` | 保留 + 踢人下线 |
| 文章管理 | `dashboard/ArticleAudit.vue` | 改造为「文章管理」：审核 + 设精品 + 隐藏 |
| 评论管理 | `dashboard/CommentAudit.vue` | 保留审核能力 |
| 数据统计 | `dashboard/Stats.vue` | 改造：用户数/在线数/范围内新增文章数，默认当天 |
| 服务器监控 | 新增 | 占位，ECharts 图表 + 接口约定 |

## 五、路由设计（重构 `src/router/index.ts`）

```
公开（PublicLayout，两栏）
  /                          Home
  /subscriptions             Subscriptions
  /follows                   Follows
  /favorites                 Favorites
  /history                   History
  /search                    Search
独立布局
  /articles/:id              ArticleDetail（三栏）
  /users/:id                 AuthorProfile
  /messages                  Messages
  /chats                     Chats
  /login                     Login
个人主页（DashboardLayout，requiresAuth，两栏）
  /dashboard                 redirect /dashboard/profile
  /dashboard/profile         个人资料
  /dashboard/password        修改密码
  /dashboard/articles        我的文章     /dashboard/drafts 草稿箱
  /dashboard/favorites       我的收藏     /dashboard/likes 我的点赞
  /dashboard/comments        我的评论     /dashboard/follows 我的关注
  /dashboard/subscriptions   我的订阅     /dashboard/columns 专栏管理
  /dashboard/history         浏览历史
  /dashboard/stats           数据统计（ADMIN）
  /dashboard/monitor         服务器监控（ADMIN）
  /dashboard/admin/users     用户管理（ADMIN）  /dashboard/admin/articles 文章管理
  /dashboard/admin/comments  评论管理（ADMIN）
兜底
  /:pathMatch(.*)*           redirect /
```

- 公开菜单页也纳入 `requiresAuth` 逻辑吗？否——公开菜单页游客可见（空态引导），仅个人主页 `/dashboard` 需登录。
- 路由守卫：保留现有 登录态→角色 两级拦截；新增 `/dashboard/monitor` 等管理路由 `meta.roles`。

## 六、组件拆分

| 组件 | 文件 | 说明 |
|------|------|------|
| NavBar | `components/NavBar.vue` | 重构：CSDN 风格顶栏 + 汉堡折叠 |
| SideMenu | `components/SideMenu.vue` | 新增：通用左侧菜单（props 驱动菜单数据） |
| ArticleCard | `components/ArticleCard.vue` | 新增：CSDN 风格文章卡片 + 分区点击 |
| ColumnCard | `components/ColumnCard.vue` | 新增/抽取：专栏卡片 |
| useInfiniteScroll | `hooks/useInfiniteScroll.ts` | 新增：无限滚动组合式函数 |
| useLayoutStore | `store/layout.ts` | 新增：sidebarCollapsed 状态 |
| useUserStore | `store/user.ts` | 保留 |

## Decisions（补充）

### 决策 7：统计/监控接口约定

- 统计页约定接口：`GET /api/system/stats/summary?range={today|7d|30d}` → `{ userCount, onlineCount, newArticleCount }`；默认 `today`。
- 服务器监控约定接口：`GET /api/monitor/servers` → 每节点 `{ cpu, memory, threads }`；接口未就绪时前端展示占位图表。
- 理由：前端先行定义契约，后端按约定实现，避免前后端各写各的。
- 风险：接口名称可能调整 → 后端实现时按本设计对齐，或前端接 mock。

## Risks / Trade-offs

- [路由重构破坏现有链接] → 迁移计划中列明旧路由 → 新路由映射，一次改完统一验证。
- [卡片分区点击误触（点收藏误进详情）] → 用 `@click.stop` 隔离交互区，点赞/收藏按钮独立事件，单测覆盖。
- [无限滚动与排序/搜索复用冲突] → `useInfiniteScroll` 暴露 `reset()`，排序或关键词变化时重置列表并重新加载。
- [统计/监控接口未实现] → 前端按约定抽象 api 层，未就绪时展示占位/空态，不影响其余页面上线。
- [Answers 移除导致功能入口消失] → 保留 `dashboard/Answers.vue` 文件与路由（不删代码），仅从菜单隐藏，后续需要可恢复。

## Migration Plan

1. 抽公共组件：NavBar 重构、新增 SideMenu/ArticleCard/useInfiniteScroll/useLayoutStore（不改变路由，先落地组件）。
2. 重构公开布局：PublicLayout 接入两栏 + 左侧公开菜单，改造 Home 为卡片流 + 无限滚动，新增订阅/关注/收藏/历史/搜索页。
3. 独立布局页：新增 AuthorProfile/Messages/Chats，改造详情页顶栏引用新 NavBar。
4. 重构个人主页：DashboardLayout 接入两栏 + 分组菜单，调整各 dashboard 页面，新增浏览历史/服务器监控占位页。
5. 路由切换：按映射表更新路径与守卫，全量回归验证（登录/注册/公开/详情/个人主页/管理页）。
6. 验收：`pnpm typecheck`、`pnpm lint`、浏览器手动走查各页面与交互。

## Open Questions

- 点赞/收藏「直接操作」是否需要登录才能看到计数实时变化？当前设计为已登录乐观更新、未登录引导登录，与 spec 一致，无需再议。
- 服务器监控的刷新频率与指标粒度（当前假设单次拉取 + 手动刷新），后端实现时再定，不影响前端结构。