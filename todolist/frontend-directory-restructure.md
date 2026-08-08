# 前端目录结构与路由重构方案（vue-web-ui/src）

> 本文档用于交给 OpenSpec 发起变更（`openspec-propose`），重构 `vue-web-ui/src` 的目录结构与路由组织。
> 目标：让前端单应用目录达到企业级规范的「按功能域分层、层级清晰、命名统一」，并与后端菜单数据保持联动一致。
> 状态：待评审（决策点已用 ✅ 标注推荐选项，实施时可在 OpenSpec 变更中复核或调整）。

---

## 1. 背景与目标

`vue-web-ui` 已从「admin + portal 双应用」合并为根级 `src/` 单应用（记忆：期望合并应用而非拆分），前端布局已切换为 CSDN 风格（`openspec/changes/frontend-page-design/`）。但随着页面数量增长，`src/views/` 与 `src/dashboard/` 出现**扁平化堆放、命名不统一、公开页与个人主页同名混淆、孤儿文件残留**等问题。本次变更只调整**目录结构与路由组织**，不改变页面 UI 行为，不改变对外 URL。

### Goals
- 目录按功能域分层，任意文件可凭路径判断「属于哪个模块 / 公开还是私有 / 什么角色可用」。
- 路由表从单文件拆分，静态路由 / 动态路由构建 / 全局守卫职责分离。
- 清理孤儿文件与死代码，消除 `composables/` 与 `hooks/` 并存。
- 同步后端菜单 `component` 字段，保证动态路由懒加载不因目录调整而失效。

### Non-Goals
- 不改变任何页面 UI、交互、样式（仅移动文件 + 改 import 路径）。
- 不改变对外 URL（`/`、`/subscriptions`、`/dashboard/*` 等原样保留，避免破坏收藏/外链哈希）。
- 不引入新依赖、不新增功能。

---

## 2. 现状分析（问题清单）

### 2.1 当前目录结构

```
src/
├── App.vue / main.ts / auto-imports.d.ts / components.d.ts / uno.css
├── components/      NavBar / SideMenu / ArticleCard / ArticleMarkdown / ColumnCard / CommentPanel / TocNav / icon-map.ts
├── composables/     useChatSocket.ts                    ← 与 hooks/ 语义重叠
├── constants/       menu.ts                             ← 死代码（仅类型别名，无引用）
├── hooks/           useArticleToc / useInfiniteScroll / useWebSocket
├── layouts/         PublicLayout / DashboardLayout（在用）、DefaultLayout / BlankLayout（孤儿）
├── router/          index.ts                            ← 静态路由 + 动态路由 + 守卫 全在一个文件
├── store/           user.ts / layout.ts
└── views/
    ├── Home.vue / ArticleDetail.vue / Login.vue / Search.vue / Subscriptions.vue / Follows.vue / Favorites.vue / History.vue / Messages.vue / Chats.vue（扁平 10 个）
    ├── users/AuthorProfile.vue                          ← 唯一文件，层级不一致
    └── dashboard/   Profile / Password / MyArticles / Drafts / Columns / Favorites / Likes / MyComments / Follows / Subscriptions / BrowseHistory / UserList / ArticleAudit / CommentAudit / Stats / Monitor（扁平 16 个）
```

### 2.2 定位到的问题

| # | 严重度 | 问题 | 证据 |
|---|--------|------|------|
| 1 | 高 | `views/` 根目录扁平堆放 10 个公开页，`users/` 仅 1 个文件，层级不一致 | `find src/views` |
| 2 | 高 | **公开页与个人主页同名语义重叠**：`views/Favorites.vue`（游客收藏流）vs `dashboard/Favorites.vue`（我的收藏），Follows/Subscriptions 同样，文件名无法区分公开/私有 | 目录对比 |
| 3 | 高 | `dashboard/` 16 个页面扁平堆放，内容管理/系统管理/运维未分组；命名不统一（`MyArticles` vs `Favorites`、`ArticleAudit` vs `UserList`） | 目录对比 |
| 4 | 高 | **后端菜单 `component` 字段与前端目录强绑定**，目录调整后必须联动修改菜单数据；且菜单 2105 配置 `dashboard/Write` 但 `Write.vue` 文件**不存在**，会走兜底逻辑落到 Profile 页 | `V1.5.0__init_rbac_menu_data.sql` vs `find src/views` |
| 5 | 中 | `router/index.ts` 单文件过重（约 220 行）：静态路由 + 动态路由构建 + 全局守卫混杂 | 文件内容 |
| 6 | 中 | `layouts/DefaultLayout.vue`、`layouts/BlankLayout.vue` 为**孤儿文件**（全仓库无引用，仅 CLAUDE.md 文本提及） | 仓库 Grep |
| 7 | 中 | `composables/` 与 `hooks/` 并存，同类组合式函数分置两处 | 目录对比 |
| 8 | 低 | `constants/menu.ts` 为死代码（仅导出 `type MenuTreeNode = MenuVO`，无引用）；`components/icon-map.ts` 是图标映射模块而非组件，放 `components/` 语义不符 | 仓库 Grep |
| 9 | 低 | `vue-web-ui/CLAUDE.md` 目录树已与现状脱节（描述的是合并前结构，layout 说明过时） | CLAUDE.md vs 实际 |

### 2.3 后端菜单 `component` 现状（`spring-cloud-system/.../db/migration/V1.5.0__init_rbac_menu_data.sql`）

动态路由靠 `lazyDashboardView()` 拼接 `../views/${component}.vue` 懒加载组件，`component` 字段即「相对 `src/views/` 的路径」。当前 17 条个人主页菜单如下（详见 §4.3 映射表）。

---

## 3. 目标目录结构

### 3.1 总览

```
src/
├── main.ts / App.vue / auto-imports.d.ts / components.d.ts / uno.css
├── api/                          # ⚠️ 见决策点 D1（当前 API 走 @sca/api 包，src/api 不存在）
├── assets/                       # 静态资源（图片/字体等，按需新增）
├── components/
│   ├── layout/                   # 布局相关组件：NavBar / SideMenu
│   ├── blog/                     # 博客业务组件：ArticleCard / ColumnCard / CommentPanel / ArticleMarkdown / TocNav
│   └── icon-map.ts               # 图标字符串 key → Naive UI 图标 VNode 的映射（见决策点 D6）
├── constants/                    # 常量（删除 menu.ts 死代码，保留其他常量）
├── hooks/                        # 统一组合式函数：useArticleToc / useInfiniteScroll / useWebSocket / useChatSocket
├── layouts/                      # PublicLayout / DashboardLayout（删除 DefaultLayout / BlankLayout）
├── router/
│   ├── index.ts                  # createRouter + scrollBehavior + 导出
│   ├── routes.ts                 # 静态路由表（公开 + 独立布局 + 登录 + 兜底）
│   ├── dynamic.ts                # 动态路由构建（buildDashboardChildren / ensureDynamicRoutes / lazyDashboardView）
│   └── guards.ts                 # 全局前置守卫（登录态 → 动态路由 → 角色）
├── store/                        # Pinia：user.ts / layout.ts
├── styles/                       # 全局样式（如覆盖组件库的样式，按需）
└── views/
    ├── auth/                     # 认证（独立布局）：Login.vue
    ├── blog/                     # 博客公开浏览（PublicLayout 两栏 / 独立布局，游客可见）
    │   ├── Home.vue              # 首页（PublicLayout 两栏）
    │   ├── Subscriptions.vue     # 订阅（PublicLayout 两栏）
    │   ├── Follows.vue           # 关注（PublicLayout 两栏）
    │   ├── Favorites.vue         # 收藏（PublicLayout 两栏）
    │   ├── History.vue           # 历史（PublicLayout 两栏）
    │   ├── Search.vue            # 搜索（PublicLayout 两栏）
    │   ├── ArticleDetail.vue     # 文章详情（独立三栏）
    │   ├── Messages.vue          # 消息通知（独立布局，占位）
    │   ├── Chats.vue             # 私信（独立布局，占位）
    │   └── AuthorProfile.vue     # 作者主页（独立布局）
    └── dashboard/                # 个人主页（DashboardLayout，requiresAuth，登录后）
        ├── profile/              # 基础：Profile.vue / Password.vue
        ├── content/              # 内容管理：MyArticles / Drafts / Write / Columns / Favorites / Likes / MyComments / Follows / Subscriptions / BrowseHistory
        ├── admin/                # 系统管理（管理角色可见）：UserList / ArticleAudit / CommentAudit
        └── ops/                  # 运维（管理角色可见）：Stats / Monitor
```

### 3.2 分层原则（写入规范）

1. **views 按「访问者视角」分三层**：`auth`（登录前后切换）→ `blog`（游客/公开浏览）→ `dashboard`（登录后个人中心）。第一层目录即回答「谁用这个页面」。
2. **dashboard 按「后端菜单分组」对齐子目录**：目录名与 `sys_menu` 的目录组（基础/内容管理/系统管理/运维）一一对应，前端目录即后端菜单的镜像，component 字段可直接从目录推导。
3. **components 按复用粒度分两层**：`layout/`（布局骨架）与 `blog/`（博客业务块）；跨业务纯工具不做组件。
4. **hooks 单一目录**：所有组合式函数统一放 `hooks/`，删除 `composables/`。
5. **文件名与路由 path 末尾段一致**：如 `/dashboard/articles` → `content/MyArticles.vue`（文件名为业务命名，见决策点 D5）。

---

## 4. 路由设计

### 4.1 路由文件拆分

| 文件 | 职责 |
|------|------|
| `router/index.ts` | 创建 `createRouter` 实例（`createWebHistory` + `scrollBehavior`），合并静态/动态路由，导出 `router` |
| `router/routes.ts` | 静态路由表：`PublicLayout` 子路由（首页/订阅/关注/收藏/历史/搜索 + 独立布局页 详情/作者主页/消息/私信）、`/login`、兜底 `/:pathMatch(.*)*` |
| `router/dynamic.ts` | 动态路由：`lazyDashboardView`（import.meta.glob 收集）、`buildDashboardChildren`、`ensureDynamicRoutes`（拉菜单 + addRoute） |
| `router/guards.ts` | 全局 `beforeEach`：登录态拦截 → 动态路由注册 → 角色校验，三段逻辑各自独立函数 |

### 4.2 路由 URL 保持不变（对外契约）

> 关键约束：**不改变任何对外 URL**。仅移动组件文件位置、调整 import 路径、更新后端菜单 `component` 字段。

| 布局 | 路由 | 组件（调整后） |
|------|------|----------------|
| PublicLayout | `/` | `views/blog/Home.vue` |
| PublicLayout | `/subscriptions` | `views/blog/Subscriptions.vue` |
| PublicLayout | `/follows` | `views/blog/Follows.vue` |
| PublicLayout | `/favorites` | `views/blog/Favorites.vue` |
| PublicLayout | `/history` | `views/blog/History.vue` |
| PublicLayout | `/search` | `views/blog/Search.vue` |
| 独立布局（PublicLayout + `meta.showSideMenu:false`） | `/articles/:id` | `views/blog/ArticleDetail.vue` |
| 独立布局（同上） | `/users/:id` | `views/blog/AuthorProfile.vue` |
| 独立布局（同上） | `/messages` | `views/blog/Messages.vue` |
| 独立布局（同上） | `/chats` | `views/blog/Chats.vue` |
| 独立布局 | `/login` | `views/auth/Login.vue` |
| DashboardLayout（动态） | `/dashboard/**` | `views/dashboard/**`（见 §4.3） |
| 兜底 | `/:pathMatch(.*)*` | `redirect: '/'` |

### 4.3 个人主页「菜单 → 组件」映射（后端菜单联动）

> 后端 `sys_menu.component` 字段为「相对 `src/views/` 的路径」，目录调整后**必须**用新 `component` 更新数据。建议新增 Flyway 迁移脚本（如 `V1.6.0__update_menu_component_paths.sql`）批量 `UPDATE`，而非改历史脚本（历史脚本已入库的库不会再执行）。

| 菜单 ID | 菜单名 | path | 旧 component | 新 component | 新文件位置 |
|---------|--------|------|--------------|--------------|-----------|
| 2101 | 个人资料 | `/dashboard/profile` | `dashboard/Profile` | `dashboard/profile/Profile` | `views/dashboard/profile/Profile.vue` |
| 2102 | 修改密码 | `/dashboard/password` | `dashboard/Password` | `dashboard/profile/Password` | `views/dashboard/profile/Password.vue` |
| 2103 | 我的文章 | `/dashboard/articles` | `dashboard/MyArticles` | `dashboard/content/MyArticles` | `views/dashboard/content/MyArticles.vue` |
| 2104 | 草稿箱 | `/dashboard/drafts` | `dashboard/Drafts` | `dashboard/content/Drafts` | `views/dashboard/content/Drafts.vue` |
| 2105 | 撰写文章 | `/dashboard/write` | `dashboard/Write` | `dashboard/content/Write` | `views/dashboard/content/Write.vue` ⚠️ 见 §4.4 |
| 2106 | 专栏管理 | `/dashboard/columns` | `dashboard/Columns` | `dashboard/content/Columns` | `views/dashboard/content/Columns.vue` |
| 2107 | 我的收藏 | `/dashboard/favorites` | `dashboard/Favorites` | `dashboard/content/Favorites` | `views/dashboard/content/Favorites.vue` |
| 2108 | 我的点赞 | `/dashboard/likes` | `dashboard/Likes` | `dashboard/content/Likes` | `views/dashboard/content/Likes.vue` |
| 2109 | 我的评论 | `/dashboard/comments` | `dashboard/MyComments` | `dashboard/content/MyComments` | `views/dashboard/content/MyComments.vue` |
| 2110 | 我的关注 | `/dashboard/follows` | `dashboard/Follows` | `dashboard/content/Follows` | `views/dashboard/content/Follows.vue` |
| 2111 | 我的订阅 | `/dashboard/subscriptions` | `dashboard/Subscriptions` | `dashboard/content/Subscriptions` | `views/dashboard/content/Subscriptions.vue` |
| 2112 | 浏览历史 | `/dashboard/history` | `dashboard/BrowseHistory` | `dashboard/content/BrowseHistory` | `views/dashboard/content/BrowseHistory.vue` |
| 2113 | 用户管理 | `/dashboard/admin/users` | `dashboard/UserList` | `dashboard/admin/UserList` | `views/dashboard/admin/UserList.vue` |
| 2114 | 文章管理 | `/dashboard/admin/articles` | `dashboard/ArticleAudit` | `dashboard/admin/ArticleAudit` | `views/dashboard/admin/ArticleAudit.vue` |
| 2115 | 评论管理 | `/dashboard/admin/comments` | `dashboard/CommentAudit` | `dashboard/admin/CommentAudit` | `views/dashboard/admin/CommentAudit.vue` |
| 2116 | 数据统计 | `/dashboard/stats` | `dashboard/Stats` | `dashboard/ops/Stats` | `views/dashboard/ops/Stats.vue` |
| 2117 | 服务器监控 | `/dashboard/monitor` | `dashboard/Monitor` | `dashboard/ops/Monitor` | `views/dashboard/ops/Monitor.vue` |

> `router/dynamic.ts` 中 `import.meta.glob('../views/dashboard/**/*.vue')`（由 `../views/dashboard/*.vue` 改为递归 glob），`lazyDashboardView` 拼接逻辑不变。

### 4.4 ⚠️ 「撰写文章」菜单指向不存在组件（需修复）

- 现状：菜单 2105 `dashboard/Write` 配置了 component，但 `src/views/dashboard/Write.vue` **不存在**，`lazyDashboardView` 兜底返回 Profile 页 → 点击「撰写文章」会错误进入个人资料页。
- 建议（二选一，在 OpenSpec proposal 时确认）：
  - ✅ 方案 A：新建 `views/dashboard/content/Write.vue`（撰写/编辑文章页，与 `frontend-page-design` 中「写文章入口」对齐），菜单 2105 保留。
  - 方案 B：若「撰写」已由顶栏 Add + 我的文章页内按钮承担，则删除菜单 2105（含 `sys_menu` 数据与 `sys_role_menu` 关联），避免无效入口。

---

## 5. 组件 / hooks / 常量归属调整

| 现状文件 | 调整动作 | 目标 |
|----------|---------|------|
| `components/NavBar.vue` | 移动 | `components/layout/NavBar.vue` |
| `components/SideMenu.vue` | 移动 | `components/layout/SideMenu.vue` |
| `components/ArticleCard.vue` | 移动 | `components/blog/ArticleCard.vue` |
| `components/ColumnCard.vue` | 移动 | `components/blog/ColumnCard.vue` |
| `components/CommentPanel.vue` | 移动 | `components/blog/CommentPanel.vue` |
| `components/ArticleMarkdown.vue` | 移动 | `components/blog/ArticleMarkdown.vue` |
| `components/TocNav.vue` | 移动 | `components/blog/TocNav.vue` |
| `components/icon-map.ts` | 移动 | `components/icon-map.ts`（保留在 components 根下，作为布局-图标共享模块；见决策点 D6） |
| `composables/useChatSocket.ts` | 移动 | `hooks/useChatSocket.ts`，删除 `composables/` |
| `constants/menu.ts` | **删除** | 死代码（仅导出 `type MenuTreeNode = MenuVO`，无引用；菜单类型已在 `@sca/types` 的 `MenuVO` 定义） |
| `layouts/DefaultLayout.vue` | **删除** | 孤儿文件（无引用） |
| `layouts/BlankLayout.vue` | **删除** | 孤儿文件（无引用） |
| `views/users/AuthorProfile.vue` | 移动 | `views/blog/AuthorProfile.vue`，删除 `views/users/` |

---

## 6. 决策点记录（供 OpenSpec 评审）

| # | 决策点 | 推荐（✅） | 替代方案 | 影响 |
|---|--------|-----------|---------|------|
| D1 | `src/api/` 是否新建目录 | ✅ 不新建，API 统一走 `@sca/api` 包（现状即如此） | 在 src 下建 api/ 收口 HTTP 封装 | src/api 不存在，新建是重复层 |
| D2 | 公开页 views 分组命名 | ✅ `views/blog/`（与后端博客域语义一致） | `views/portal/`、`views/public/` | 影响 import 路径与文档 |
| D3 | dashboard 子目录分组 | ✅ 按后端菜单分组：`profile/content/admin/ops` | 按角色分组 `user/admin`；保持扁平 | 分组改变需联动后端菜单 component 字段 |
| D4 | 公开页与个人主页同名页（Favorites/Follows/Subscriptions） | ✅ 保留双份，目录区分（`blog/` vs `dashboard/content/`） | 合并为一份复用组件 | 两页交互形态不同（空态引导 vs 完整管理），抽象成本高 |
| D5 | dashboard 页面命名统一 | ✅ 保持现有业务命名（`MyArticles/ArticleAudit` 等），仅移动到分组目录 | 全部改为 `XxxManage` 等统一后缀 | 重命名会增大 diff 与后端联动面，暂不列入本次 |
| D6 | `icon-map.ts` 归属 | ✅ 保留 `components/icon-map.ts`（渲染 VNode 的共享模块，供 SideMenu 消费） | 移入 `constants/`（不适合，非纯数据）；移入 `utils/` | 不影响功能 |
| D7 | 孤儿文件删除 | ✅ 删除 `DefaultLayout/BlankLayout/constants/menu.ts` | 保留（延续 Answers.vue 保留习惯） | 无引用的死代码会误导学习者，与项目「注释指向真实代码」原则冲突 |
| D8 | 后端菜单联动方式 | ✅ 新增 Flyway 迁移脚本 `UPDATE sys_menu SET component=...` | 直接改 `V1.5.0` 历史脚本 | 历史脚本对已初始化库不生效，必须新增迁移 |

---

## 7. 迁移步骤（建议顺序）

1. **后端菜单数据先行**：编写 Flyway 迁移脚本 `V1.6.0__update_menu_component_paths.sql`，按 §4.3 映射表批量 `UPDATE sys_menu.component`（幂等，`WHERE id IN (...)`）。
2. **目录移动（纯移动，不改内容）**：按 §3.1 与 §5 移动组件/hooks/views 文件，删除孤儿文件与死代码。
3. **修复 import 路径**：`git grep` 全量搜旧路径（`@/components/NavBar`、`@/views/dashboard/Profile`、`@/composables/useChatSocket` 等），逐一更新。
4. **拆分 router**：新建 `router/routes.ts`、`router/dynamic.ts`、`router/guards.ts`，`index.ts` 只保留实例创建；`dynamic.ts` 的 glob 改为 `../views/dashboard/**/*.vue`。
5. **处理「撰写文章」缺页**：按 §4.4 方案 A 新建 `Write.vue` 或方案 B 删菜单。
6. **同步文档**：更新 `vue-web-ui/CLAUDE.md` 的 §2 目录树与 layouts 说明（删除 DefaultLayout/BlankLayout 描述，修正 src/api 不存在）。
7. **验收**：`pnpm typecheck`、`pnpm lint`、启动 dev 后浏览器走查：公开两栏页 / 文章详情 / 作者主页 / 登录 / 个人主页各菜单（含 admin 菜单）/ 撰写文章入口 / 兜底路由。

---

## 8. 验收标准

- [ ] `pnpm typecheck` 通过，无飘红的 import 路径。
- [ ] `pnpm lint` 通过（注：项目已知 ESLint 9 与 `.eslintrc.cjs` 不兼容，此条为既有问题，本次不修，见记忆）。
- [ ] 目录结构符合 §3.1，`find src` 无孤儿文件、无 `composables/`、无 `constants/menu.ts`。
- [ ] 后端菜单 `component` 更新后，`GET /api/system/menus/my` 返回的每条叶子菜单都能命中真实组件（不再触发 Profile 兜底）。
- [ ] 所有对外 URL 与书签/外链行为不变（`/`、`/subscriptions`、`/articles/:id`、`/dashboard/*`）。
- [ ] `vue-web-ui/CLAUDE.md` 目录树与现状一致。

---

## 9. 风险与注意事项

1. **后端菜单联动是硬依赖**：若只动前端目录不动 `sys_menu.component`，个人主页所有菜单将全部走兜底逻辑，表现为「点什么都是个人资料页」。必须前后端同步上线。
2. **import.meta.glob 模式变更**：`../views/dashboard/*.vue` → `../views/dashboard/**/*.vue`，漏改会导致子目录页面无法匹配、全部兜底。
3. **`vue-router` 组件路径与后端 component 字段双份维护**：本次已用目录镜像后端分组缓解；后续新增页面时，前端目录名、文件名与后端 `component` 字段必须一致（写入规范提醒）。
4. **「撰写文章」缺页为既有 bug**：本次迁移顺手修复，避免重构后继续存在无效入口。
5. **不改变 URL 是硬约束**：任何「顺手把 `/subscriptions` 改成 `/blog/subscriptions`」的想法都会破坏已收藏链接，禁止。