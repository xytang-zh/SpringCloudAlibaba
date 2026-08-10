## Context

现状（见 proposal.md - Why）关键点：

- 交互元素大多已用 Naive UI（`n-button`/`n-input`/`n-select`/`n-form`/`n-modal`/`n-data-table`/`n-empty`/`n-tag` 等），主要缺口集中在两处：
  1. **卡片容器用裸 `div` 模拟**：如 `ArticleCard.vue` 外层 `div.bg-white.rounded-lg.border.border-border.shadow-card`、首页/详情页等区块，未用 `n-card`
  2. **内容区宽度受 `max-w-*` 居中约束**：`PublicLayout` 内容卡 `max-w-6xl mx-auto`、`Home.vue` 内容 `max-w-5xl mx-auto`、`DashboardLayout` 内页卡 `max-w-6xl mx-auto`
- 参考设计稿（`img.png`，MasterGo 单色浅灰线框图）：顶栏 + 左侧窄菜单栏 + 主内容区白色卡片，内容区占满父容器宽度
- 主题：Naive UI `themeOverrides` 已定制主色 indigo `#6366f1` 与圆角（见 `frontend-ui-redesign` 变更，未归档但其 token 已落地）

## Goals / Non-Goals

**Goals:**
- 消除"裸 `div` + 手写边框/圆角/阴影"模拟卡片的外观，统一收敛到 `n-card`
- 主内容区宽度占满父容器（去 `max-w-*` 居中），高度撑满可滚动
- 建立一套 `n-card` 层级规范（面板卡/页面卡/区块卡/列表卡），全站复用
- 逐页走查，统一 `n-card` 的 `bordered`/内边距，消除嵌套双重边框

**Non-Goals:**
- 不改路由 path/name、接口、权限逻辑、页面信息架构
- 不做深色模式、不引入新 UI 库/图标集
- 不重做 `themeOverrides` 设计 token（沿用现有 indigo 体系）
- 不处理 `ArticleMarkdown` 渲染内容内的样式（Markdown 正文排版独立）

## 决策（Decisions）

### D1：内容区撑满策略

**决策**：移除内容区 `max-w-*` + `mx-auto` 居中，改为 `w-full` 占满。

- `PublicLayout`：页面内容卡 `max-w-6xl w-full mx-auto flex-1` → `w-full flex-1`（保留 `n-card` 作页面容器）
- `Home.vue`：内容容器 `max-w-5xl mx-auto px-4 py-6` → `w-full px-4 py-6`
- `DashboardLayout`：内页卡 `max-w-6xl w-full mx-auto flex-1` → `w-full flex-1`；`meta.noCard` 宽幅页保持
- 详情页/作者主页等独立布局：内容区同样去除宽度上限

**替代方案**：保留 `max-w-6xl` 仅居中 → 被否，用户明确要求"宽度也撑满"，参考设计稿也是全宽。

### D2：`n-card` 层级规范

**决策**：定义四级 `n-card` 用法，全站套用：

```
┌─ ① 面板卡（布局层，仅 DashboardLayout 右侧）──────────┐
│  n-card :bordered="false"  去默认内边距，承载滚动区      │
│   ┌─ ② 页面卡（每页一层，宽度撑满）────────────────┐  │
│   │  n-card :bordered="true"  页面主内容容器          │  │
│   │   ┌─ ③ 区块卡（页内分组）───────────────────┐  │  │
│   │   │  n-card  bordered 统一 true（查询表单/    │  │  │
│   │   │  统计卡/作者信息/表单区）                  │  │  │
│   │   └──────────────────────────────────────┘  │  │
│   │   ┌─ ④ 列表项卡（列表行）──────────────────┐  │  │
│   │   │  文章卡/收藏卡/评论卡等 → 单个 n-card     │  │  │
│   │   └──────────────────────────────────────┘  │  │
│   └───────────────────────────────────────────┘  │
└───────────────────────────────────────────────────┘
```

- ① 面板卡：`bordered=false` + `content-style` 去内边距（现状已如此，保持不变）
- ② 页面卡：`bordered=true`，宽度 `w-full`（不再 `max-w`），内边距用默认值
- ③ 区块卡：查询表单、统计卡片组、作者信息卡、表单区等，一律 `bordered=true`，圆角走 `themeOverrides`（`--radius-lg` 12px）
- ④ 列表项卡：`ArticleCard` 外层由裸 `div` 改 `n-card`（`bordered=true`），作为全站列表卡基座

**替代方案**：区块卡用 `bordered=false` + 白底，靠页面卡背景区分 → 被否，浅灰页底下 `bordered=false` 卡片与背景区分弱，且与设计稿"白色卡片"不符。

### D3：`ArticleCard` 组件化改造

**决策**：`ArticleCard.vue` 外层 `div`（`bg-white rounded-lg border ... shadow-card card-hover`）改为 `n-card`：

- 外层 `n-card` 接管圆角/边框/阴影（`card-hover` hover 上浮阴影保留为 `n-card` 样式覆盖）
- 内层作者区/标题区/互动区保留 `div`（纯布局），图标统一经 `icons.ts`（现状已是）
- 列表页（首页/关注/收藏/历史/搜索/作者主页）复用改造后的 `ArticleCard`

**替代方案**：保留 `div` 并在 `design.md` 声明豁免 → 被否，与"区块语义必须 `n-card`"规格冲突。

### D4：交互元素组件化清单

**决策**：逐页走查，以下模式必须替换为 Naive UI：

| 现状（原生/CSS 模拟） | 替换 |
|----------------------|------|
| `<a>` / `<span>` 按钮 | `n-button`（text/quaternary） |
| `<input>`/`<textarea>` | `n-input` |
| `<ul>/<li>` 列表 | `n-list`/`n-card` 列表项 |
| 手写分页 `<div>` | `n-pagination` |
| `<span>` 状态标签 | `n-tag` |
| 手写空态 | `n-empty` |
| 手写 loading | `n-spin`/`n-skeleton` |
| `<i>`/SVG/emoji 图标 | `n-icon` + `icons.ts` |

**替代方案**：仅对新增页面执行，存量页面不动 → 被否，用户要求"所有页面统一"。

## 逐页改造要点

| 页面 | 改造内容 |
|------|---------|
| `layouts/PublicLayout.vue` | 内容卡去 `max-w-6xl`，`w-full flex-1` |
| `layouts/DashboardLayout.vue` | 内页卡去 `max-w-6xl`，`w-full flex-1`；面包屑区保持 |
| `views/Home.vue` | 内容容器去 `max-w-5xl mx-auto`；排序工具条 `n-radio-group` 保持 |
| `views/Search.vue` | 去居中；结果卡与首页卡视觉统一（n-card） |
| `views/ArticleDetail.vue` | 主内容区去宽度上限；正文列保持 `max-w-760px` 居中（已确认），目录/评论自适应；残留 teal 色改 indigo |
| `views/users/AuthorProfile.vue` | 作者信息卡改 `n-card`；文章流复用 `ArticleCard` |
| `views/Messages.vue` | 消息列表项改 `n-card`/`n-list`，未读底色保留 |
| `views/Login.vue` | 登录卡片已是 `n-card` 视觉，微调阴影/圆角 |
| `views/home/Profile.vue` | 表单区 `n-card` 承载；性别/生日置灰控件保持禁用 |
| `views/home/Password.vue` | `n-card` + `n-form-item` 三密输入 + 校验 |
| `views/article/MyArticles.vue` | 列表行卡改 `n-card`；状态 `n-tag`；分页 `n-pagination` |
| `views/article/Drafts.vue` | 同 MyArticles 列表卡规范 |
| `views/article/Write.vue` | 保持宽幅（`meta.noCard`）；标题/摘要/正文 `n-input` |
| `views/home/Favorites.vue` / `Likes.vue` / `Follows.vue` / `History.vue` | 复用 `ArticleCard`；空态 `n-empty`；去居中 |
| `views/stats/Stats.vue` | 统计卡组 `n-card` 网格；保留 ECharts |
| `views/monitor/Monitor.vue` | 仅容器组件化（已确认）：容器 `n-card`、统一视觉；保留 vue-echarts 与 WebSocket 机制不变 |
| `views/system/UserList.vue` | 已组件化良好，仅去外层 `w-full` 无碍；表格/弹窗保持 |

## Risks / Trade-offs

- [改动面广（约 20 个页面/组件）] → 按"布局 → 通用卡片 → 公开页 → dashboard → 独立页"分批，每批 `pnpm typecheck` + 浏览器走查
- [`n-card` 改 `div` 后默认内边距不一致] → 页面卡沿用默认 padding，区块卡不设 `content-style`，统一交给 themeOverrides
- [`ArticleCard` 改 `n-card` 后 hover 阴影需保留] → 通过 `n-card` 的 `style`/类覆盖 `--shadow-card`/`--shadow-hover`，走查确认
- [移除 `max-w` 后文本行过长影响阅读] → 文章详情正文保持 `max-w-760px` 内容列；列表卡全宽但文案单行截断（现状已 `line-clamp`）
- [lint 不可用（ESLint 9 与 `.eslintrc.cjs` 不兼容，既有问题）] → 以 `pnpm typecheck` + 浏览器走查为准

## Migration Plan

1. 布局层：`PublicLayout` / `DashboardLayout` 去 `max-w`，内容区撑满
2. 通用卡片：`ArticleCard` 外层 `div` → `n-card`，验证列表各页视觉
3. 公开页：首页/搜索/关注/收藏/历史/作者主页/详情/消息 逐页组件化 + 撑满
4. dashboard 页：个人资料/密码/我的文章/草稿/收藏等列表卡 + 表单卡统一
5. 管理页：Stats/Monitor/UserList 走查收口
6. 全站回归：`pnpm typecheck` + `pnpm build` + 浏览器走查关键路径（首页/详情/登录/home）

## 已确认细节

- **文章详情页正文列**：保持 `max-w-760px` 居中，左右目录/评论自适应（用户确认）
- **服务器监控页**：本次仅容器组件化（`n-card` + 视觉统一），不依赖 WebSocket 数据就绪（用户确认）