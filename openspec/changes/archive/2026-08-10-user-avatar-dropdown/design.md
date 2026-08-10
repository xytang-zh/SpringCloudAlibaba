# 顶栏头像悬浮下拉菜单 — 技术设计

## Context

现状（参考 proposal.md - Why / What Changes）：

- `vue-web-ui/src/components/NavBar.vue` 已登录侧仅一个头像按钮，`click → router.push('/home')`，无昵称/统计/下拉。
- 遗留下拉实现只有 `layouts/DefaultLayout.vue`（`n-dropdown` + `trigger="click"`，仅「个人主页/退出登录」两项），已废弃且未挂接当前路由。
- 登录态与基础信息在 `store/user.ts`（`userInfo: UserInfoVO`，来自 `/api/auth/me`，**无统计字段**）；粉丝/关注数在 `UserVO`（`followCount`/`followerCount`，来自 `GET /api/blog/users/me/mine`），**无获赞数**。
- 后端 `blog` 服务 `FollowServiceImpl.toVO()` 逐用户统计关注/粉丝数；`blog_article.likes` 为每篇文章冗余点赞数；`blog_like` 为点赞明细表。
- 个人中心为**动态路由**（`/menus/my` 菜单树 → `router.addRoute` 注册 `/home/*`），`toRouteName` 生成 `Home-{seg}` 风格 name。

## Goals / Non-Goals

**Goals:**
- 登录后顶栏头像悬浮即展开「信息卡片 + 快捷菜单」，点击头像直达个人主页。
- 信息卡片展示头像/昵称/粉丝/关注/获赞，数据来自单一资料接口，个人主页与下拉卡片复用。
- 个人中心路由设计固化为可复用的规范基线（常量 + 命名 + 层级），消除魔法字符串。

**Non-Goals:**
- 不新增后端缓存/异步统计架构（获赞数与关注/粉丝数同口径，逐用户计数即可）。
- 不推翻 `/home` 前缀（已归档决策），不改造动态菜单驱动机制本身。
- 不新增快捷菜单项（保持四项），不迁移 `/messages` 等独立页路径。

## Decisions

### D1 交互实现：Naive UI `n-dropdown`（hover 触发）+ 自定义头部

结构：`n-dropdown` 包裹头像触发器，`trigger="hover"`，`#header` 插槽承载信息卡片，`options` 承载四个菜单项。

```
┌──────────────────────────────────────┐
│  #header 信息卡片（n-dropdown__header） │
│  (avatar) 昵称                         │
│  粉丝 123 · 关注 45 · 获赞 678          │
│  ────────── divider ────────────────── │
│  我的主页   → /home/profile            │
│  我的关注   → /home/follows            │
│  我的收藏   → /home/favorites          │
│  退出                                   │
└──────────────────────────────────────┘
```

- 触发器（头像按钮）本身 `@click` 仍跳 `/home`（点击头像直达个人主页，与「我的主页」同目标）；「悬浮」展开、点击也展开均由 `n-dropdown` 管理，头像点击与下拉 select 互不冲突（头像点击走触发器 click，select 走菜单）。
- 菜单项用 `key` 分发：`profile` / `follows` / `favorites` / `logout`；`handleDropdown(key)` 按 key 跳转或登出。
- **替代方案**：`options` 全部用 `type: 'render'` 自定义渲染信息区。弃用理由：header 插槽是 Naive UI 原生分隔方案，语义清晰、样式继承默认，自定义 render 需自绘分隔线且难以复用下拉默认样式。

### D2 数据流：`userStore.profile` 承载统计型资料

`/api/auth/me`（`userInfo`）只有基础信息；统计字段在 `/api/blog/users/me/mine`（`UserVO`）。为使下拉卡片与个人主页 `Profile.vue` 复用同一份数据、避免重复请求：

- `store/user.ts` 新增 state `profile: UserVO | null` 与 action `fetchProfile()`（内部调 `userApi.getMyProfile()`）。
- `NavBar` 挂载时若已登录则 `fetchProfile()`（失败静默，统计以 0 兜底）；路由守卫进入 `/home` 时由 `Profile.vue` 复用已加载的 `profile`。
- 登出/失效时随 `reset()` 一并清空 `profile`。

### D3 获赞数后端统计：`SUM(blog_article.likes)` 冗余聚合

「获赞数」= 该用户所有**未删除**文章被点赞的总数。`blog_article.likes` 已由点赞服务实时维护，直接聚合即可：

```sql
SELECT COALESCE(SUM(likes), 0) FROM blog_article WHERE author_id = ? AND deleted = 0
```

- `blog/vo/UserVO.java` 新增字段 `likeCount`（`@Schema` 描述为「获赞数（所有文章被点赞总数）」）。
- `ArticleMapper` 新增 `selectLikeCountSum(authorId)`（`@Select` 注解 SQL，避免 XML），`FollowServiceImpl.getProfile()` 填充 `likeCount`；`followers/following` 列表**不**统计（返回 `likeCount=0/null`，避免列表查询额外开销）。
- **替代方案**：`blog_like JOIN blog_article` 精确计数。弃用理由：需 join 明细表，列表场景开销大；`blog_article.likes` 冗余字段本就在做点赞数展示（`ArticleVO`），口径一致、走 `author_id` 索引，改动最小。

### D4 路由目标常量收敛：`constants/routes.ts`

新增 `vue-web-ui/src/constants/routes.ts`，集中定义个人中心入口路径，`NavBar`/其他组件**禁止**散落魔法字符串：

```ts
export const ROUTE = {
  HOME: '/home',
  PROFILE: '/home/profile',
  FOLLOWS: '/home/follows',
  FAVORITES: '/home/favorites',
  LOGIN: '/login',
} as const
```

> 契约注记：动态路由的 `path` 由后端菜单 SQL（`system_menu.path`）驱动，本常量取值 `main` 数据一致（`04-sca-system-tables.sql` 中 `/home/profile`、`/home/follows`、`/home/favorites`）。

### D5 企业级路由设计规范（本变更固化的基线）

沿用现有「布局路由 + 动态菜单」架构，将全站路由设计规范化为以下要点（后续扩展遵循）：

1. **URL 即状态（Deep-linkable）**：每类页面有稳定、可收藏/可分享的 URL；资源页带 ID 可深链（`/articles/:id`、`/users/:id`）；未登录访问受保护页跳 `/login?redirect=原路径`，登录后回跳。
2. **分层语义**：`PublicLayout`（公开单栏）／`DashboardLayout`（个人中心带侧栏）／`BlankLayout`（登录），页面作为嵌套 `children` 挂到布局下；`/home/*` 为登录后个人中心命名空间。
3. **path 规范**：全小写 `kebab-case`；资源名复数名词（`/articles`）；动态段用 `:id`，不把资源层级塞进查询串。
4. **route name 规范**：`PascalCase` + 层级前缀（`Home`、`HomeProfile`、`HomeFavorites`…）；将现有 `Home-{seg}` 规整为 `Home{Seg}`（`toRouteName` 改为 PascalCase 拼接），DevTools 与编程式导航可读性更好。
5. **权限模型**：`meta.requiresAuth`（登录保护）+ 动态菜单驱动（RBAC）+ `router.beforeEach` 统一守卫；未授权（菜单未分配）→ 动态路由未注册 → 兜底重定向，路由与权限配置解耦。
6. **meta 元信息**：`title` 驱动 `document.title`；预留 `icon`/`keepAlive`/`activeMenu`/`hideInMenu` 语义。
7. **可靠兜底**：`/:pathMatch(.*)*` → 重定向首页；层级深的未授权页回退 `/home/profile`。
8. **懒加载**：页面组件一律 `() => import(...)`。

**个人中心路由表（保持后端菜单驱动，path 不变）：**

```
/home (HomeCenter, DashboardLayout, requiresAuth, redirect /home/profile)
├── /home/profile     HomeProfile     个人主页
├── /home/articles    HomeArticles    我的文章
├── /home/drafts      HomeDrafts      草稿箱
├── /home/write       HomeWrite       写文章
├── /home/favorites   HomeFavorites   我的收藏
├── /home/likes       HomeLikes       我的点赞
├── /home/follows     HomeFollows     我的关注
├── /home/history     HomeHistory     浏览历史
└── /home/password    HomePassword    修改密码   （管理侧按角色菜单注入）
```

公开区：`/`(Home)、`/search`(Search)、`/articles/:id`(ArticleDetail)、`/users/:id`(AuthorProfile)、`/messages`(Messages)；认证区：`/login`(Login)。

## Risks / Trade-offs

- **冗余计数口径偏差**：`blog_article.likes` 若存在取消点赞/删除文章的时序（如异步回写）会导致瞬时偏差 → 与 `ArticleVO` 点赞数展示同源，口径一致；删除文章走逻辑删除（`deleted=1`），`SUM` 已过滤。
- **列表查询误带统计**：`followers/following` 若复用 `getProfile` 逻辑会给每个用户算一次 `SUM(likes)`，列表场景 N 次查询 → 明确「列表不填充 likeCount」，仅 `getProfile` 统计。
- **下拉在窄屏/触屏无 hover**：桌面悬浮展开在触屏设备退化为点击展开 → 保持 `n-dropdown` 默认 `trigger` 兼容（Naive UI 触屏点击亦可展开），不引入额外响应式逻辑。
- **覆盖范围**：顶栏交互变化影响所有登录角色，回归需覆盖 USER/AUTHOR/ADMIN 三角色 → 断言登录后悬浮展开、三项菜单跳转、退出回首页、未登录显示登录按钮。

## Migration Plan

1. 后端：`UserVO` 加 `likeCount` → `ArticleMapper` 加聚合方法 → `FollowServiceImpl.getProfile` 填充。接口 `GET /api/blog/users/me/mine` 增量字段，向后兼容，直接部署。
2. 前端：`@sca/types` `UserVO` 加 `likeCount` → `userStore` 增 `profile`+`fetchProfile` → `NavBar` 改下拉 → `constants/routes.ts` → `router` 的 `toRouteName` 规整。
3. 联调：登录后悬浮头像核对三统计与四菜单跳转；`Profile.vue` 复用 `profile` 无重复请求。
4. 回滚：前端改动可独立回退到「头像点击跳转」；后端仅新增字段，无破坏性变更。

## Open Questions

- 无（路由常量与后端菜单 path 的同步约束已在 D4 注记，属实现期对齐项，不改变 spec/方案/任务拆分）。