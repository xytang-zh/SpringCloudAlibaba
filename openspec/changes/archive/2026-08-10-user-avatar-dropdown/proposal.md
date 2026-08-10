# 顶栏用户头像悬浮下拉菜单与个人中心路由规范

## Why

当前顶栏（`NavBar.vue`）登录后右侧仅有单个头像按钮（点击直接跳 `/home`），无昵称、无粉丝/关注/获赞等社交数据展示，也缺少「我的主页/我的关注/我的收藏/退出」等常用入口；同时全站路由虽然已基本规范（小写 kebab-case、懒加载、动态菜单驱动），但路由命名（如 `Home-center`、`Home-profile`）与新增「个人中心」入口的目标路径缺少统一、可复用的定义。本次变更把顶栏头像升级为企业级「个人信息卡片 + 快捷菜单」下拉交互，并将个人中心路由设计固化为规范，提升登录后导航效率与代码可维护性。

## What Changes

- **前端交互**：`NavBar.vue` 已登录头像从「点击跳转」改为「**鼠标悬浮展开下拉菜单**」；下拉顶部展示 用户头像 + 昵称 + 三列统计（粉丝数 / 关注数 / 获赞数），下方菜单项为「我的主页 / 我的关注 / 我的收藏 / 退出」。
- **跳转行为**：点击头像**直接**跳转个人主页 `/home`（内部重定向到 `/home/profile`）；菜单「我的主页」→ `/home/profile`、「我的关注」→ `/home/follows`、「我的收藏」→ `/home/favorites`、「退出」→ 调登出接口并回首页。
- **数据契约**：个人中心跳转目标路径收敛为前端常量（`constants/routes.ts`），杜绝魔法字符串散落。
- **后端数据**：社交用户出参 `UserVO` 新增 **获赞数 `likeCount`**（该昵称用户**所有文章被点赞的总数**）；由 `GET /api/blog/users/me/mine`（`getMyProfile`）一并返回，供头像下拉卡片与个人主页复用。
- **路由设计规范**：将个人中心路由设计固化为企业级规范（URL 分层、命名、布局嵌套、权限与深链策略），作为本仓库后续路由扩展的基线，见 `design.md`。

## Capabilities

### New Capabilities
- `user-avatar-dropdown`: 顶栏用户头像下拉菜单能力——登录后悬浮头像展开「头像/昵称/粉丝数/关注数/获赞数」信息卡片与「我的主页/我的关注/我的收藏/退出」快捷菜单，点击头像跳转个人主页；未登录保持「登录」按钮。

### Modified Capabilities
- `user-center`: 用户资料展示新增「获赞数」统计——`getMyProfile` 返回 `likeCount`（所有文章被点赞总数），头像下拉卡片与个人主页统一展示该字段。

## Impact

### 涉及模块
- **前端**：`vue-web-ui/src/components/NavBar.vue`（头像下拉改造）、`vue-web-ui/src/constants/routes.ts`（新增，路由目标常量收敛）、`vue-web-ui/src/router/index.ts`（个人中心动态路由命名规整）、`vue-web-ui/packages/types/src/system.ts`（`UserVO` 新增 `likeCount`）、`vue-web-ui/packages/api/src/services/user.ts`（复用 `getMyProfile`）。
- **后端**：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/.../vo/UserVO.java`（新增 `likeCount`）与 `.../service/impl/FollowServiceImpl.java` 的 `toVO()`（统计获赞数），或 `getProfile()` 聚合逻辑。
- **路由规范文档**：`openspec/specs/user-center`（delta）、`openspec/specs/user-avatar-dropdown`（新增）。
- 知识型文档 `个人博客项目需求文档.md` / `sca-system-db-table-analysis.md` 引用不改动。

### 影响面
- `GET /api/blog/users/me/mine`（`getMyProfile`）响应体增加一个字段，前后端契约需同步（向后兼容，旧字段不变）。
- 顶栏交互变化影响所有角色（USER/AUTHOR/ADMIN）登录后的导航体验；`DefaultLayout.vue` 遗留下拉已废弃且未挂接路由，不在本次改造范围（随布局清理移除）。

## Non-goals

- **不新增**「我的点赞」「浏览历史」「草稿箱」等更多快捷入口（保持菜单四项：我的主页/我的关注/我的收藏/退出；其余仍从左侧菜单进入）。
- **不重构** `/home` 前缀本身（`/dashboard → /home` 迁移已在前序变更归档，不在本次推翻）。
- **不开发** 后端「获赞数」的缓存/异步统计架构（当前 `toVO` 逐用户计数，与关注数/粉丝数口径一致，后续数据量大再做聚合优化）。
- **不改变** 登录/登出认证逻辑、令牌刷新、以及「未登录点击头像提示登录」的既有流程。
- **不引入** 新依赖或新路由可配置化框架（沿用现有 Vue Router + 动态菜单驱动）。

## Routes Design（企业级路由规范约定，详见 design.md）

| 路由 | 名称 Name | 页面 | 布局 | 权限 |
|------|-----------|------|------|------|
| `/` | Home | 首页 | PublicLayout | 公开 |
| `/search` | Search | 搜索 | PublicLayout | 公开 |
| `/articles/:id` | ArticleDetail | 文章详情 | PublicLayout | 公开 |
| `/users/:id` | AuthorProfile | 作者主页 | PublicLayout | 公开 |
| `/messages` | Messages | 消息 | PublicLayout | requiresAuth |
| `/login` | Login | 登录 | Blank | 公开 |
| `/home` | HomeCenter | 用户中心（父路由） | DashboardLayout | requiresAuth |
| `/home/profile` | HomeProfile | 我的主页 | DashboardLayout | requiresAuth |
| `/home/follows` | HomeFollows | 我的关注 | DashboardLayout | requiresAuth |
| `/home/favorites` | HomeFavorites | 我的收藏 | DashboardLayout | requiresAuth |
| `/:pathMatch(.*)*` | NotFound | 兜底 | — | 重定向 `/` |

> 动态菜单路由命名从 `Home-{seg}`（连字符）规整为 `Home{Seg}`（PascalCase 层级前缀），保持 path 不变。