## Context

前端已落地 CSDN 风格布局（顶栏 + 两栏），页面结构完整，但视觉停留在"朴素灰白 + Naive UI 默认样式"，缺少统一设计系统。现状关键点：

- 主题：`@sca/ui/src/index.ts` 的 `themeOverrides` 仅覆盖主色（indigo `#6366f1`）与少量圆角
- 图标：仅 `@vicons/ionicons5`（xicons 生态之一），菜单图标经 `components/icon-map.ts` 集中映射，页面内仍有散落 `import { xxx } from '@vicons/ionicons5'`
- 布局：`PublicLayout`（公开两栏）/ `DashboardLayout`（个人主页两栏）/ `NavBar`（全站顶栏）；详情页/作者主页/消息为独立布局（`meta.showSideMenu=false`）
- 页面用大量 UnoCSS 原子类 + 少量 scoped CSS，颜色散落 `gray-*`、`text-indigo-*` 等；部分页面保留旧 scoped 样式（如 `ArticleDetail.vue` 的 teal `#0d9488` 主色，与全局 indigo 不一致）
- 路由：`router/index.ts` 静态公开路由 + 登录后按后端菜单动态注册 `/dashboard/*`

本变更目标见 `proposal.md` — Why。以下是实现层设计。

## Goals / Non-Goals

**Goals:**
- 沉淀一套可复用设计 token（色板/字体/间距/圆角/阴影/层级），覆盖 `@sca/ui` themeOverrides 与 UnoCSS 预设
- 统一图标规范：全站图标收敛到 xicons（`@vicons/*`），经 `icon-map.ts` 与统一图标引用方式使用
- 逐页给出视觉设计（含 ASCII 线框图、组件清单、交互细节）与路由对照，可直接指导编码
- 消除页面视觉割裂（如详情页 teal 与全局 indigo 冲突）

**Non-Goals:**
- 不改路由 path / name、不改接口、不改权限逻辑（仅可能补充视觉 meta）
- 不做深色模式（后续单独变更）
- 不引入新 UI 库、不引入设计系统框架（如 storybook）

## 设计系统（Design System）

### 1. 设计 Token

| Token | 值 | 用途 |
|-------|-----|------|
| `--brand-primary` | `#6366f1`（indigo-500） | 品牌主色：按钮/链接/选中态/图标 |
| `--brand-hover` | `#818cf8`（indigo-400） | hover / 高亮 |
| `--brand-pressed` | `#4f46e5`（indigo-600） | 按下 |
| `--brand-bg` | `#eef2ff`（indigo-50） | 浅色强调底（选中菜单/激活 tab） |
| `--success` | `#18a058` | 成功/正常 |
| `--warning` | `#f0a020` | 警告/待审 |
| `--error` | `#d03050` | 错误/删除 |
| `--info` | `#2080f0` | 信息 |
| `--text-1` | `#18181b` | 一级文本（标题） |
| `--text-2` | `#3f3f46` | 二级文本 |
| `--text-3` | `#71717a` | 三级文本（次要） |
| `--border` | `#e4e4e7` | 边框 |
| `--border-light` | `#f4f4f5` | 分割线 |
| `--bg-page` | `#fafafa` | 页面底色 |
| `--bg-card` | `#ffffff` | 卡片底色 |
| `--radius-sm` | `6px` | 小圆角（tag/输入框） |
| `--radius-md` | `8px` | 中圆角（按钮/选择器） |
| `--radius-lg` | `12px` | 大圆角（卡片/弹窗） |
| `--radius-full` | `999px` | 圆形（头像/胶囊按钮） |
| `--shadow-card` | `0 1px 2px rgba(0,0,0,.04)` | 卡片静态阴影 |
| `--shadow-hover` | `0 4px 12px rgba(24,24,27,.08)` | 卡片 hover 阴影 |
| `--shadow-pop` | `0 4px 16px rgba(24,24,27,.12)` | 弹窗/下拉阴影 |
| `--sp-base` | `4px` | 间距基准（4px 刻度） |

**落地位置**：
- UnoCSS 预设：`vue-web-ui/packages/uno-preset/` 暴露 `designTokens`（`colors.brand/success/...`、`borderRadius`、`boxShadow`、`spacing`），供 `uno.config.ts` 合并
- Naive UI：`@sca/ui/src/index.ts` 的 `themeOverrides` 扩展为完整 `common` 段（primary/error/warning/success/info + borderRadius + fontSize + boxShadow）

### 2. Naive UI 主题覆盖（themeOverrides 扩展）

```ts
export const themeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: '#6366f1',
    primaryColorHover: '#818cf8',
    primaryColorPressed: '#4f46e5',
    primaryColorSuppl: '#818cf8',
    infoColor: '#2080f0',
    successColor: '#18a058',
    warningColor: '#f0a020',
    errorColor: '#d03050',
    borderRadius: '8px',
    borderRadiusSmall: '6px',
    fontFamily: 'Inter, "PingFang SC", "Microsoft YaHei", system-ui, sans-serif'
  },
  Button: { borderRadiusMedium: '8px', borderRadiusLarge: '10px' },
  Card: { borderRadius: '12px' },
  Menu: { itemBorderRadius: '6px' },
  Tag: { borderRadius: '6px' },
  Input: { borderRadius: '8px' },
  DataTable: { borderRadius: '12px' },
  Modal: { borderRadius: '12px' }
}
```

> 主色放弃首屏强渐变（`Login.vue` 的 indigo→violet 渐变保留为登录页专属氛围），全站组件统一 indigo 系。

### 3. 图标规范（xicons）

- **唯一图标来源**：xicons 生态的 `@vicons/*`；当前已装 `@vicons/ionicons5`，本变更**保持 ionicons5 作为全站统一图标集**，不新增多套风格（避免混用）
- **菜单/导航图标**：一律经 `components/icon-map.ts` 的 key 映射（图标 key 由后端菜单数据下发）
- **页面内功能图标**：统一从 `@vicons/ionicons5` 导入，建议在 `components/icons.ts` 汇总后按需引用，禁止散落大段 import 列表
- **禁用**：`<i>` / `<span>` 内嵌 SVG / emoji 充当功能图标

```ts
// components/icons.ts —— 全站功能图标统一出口（示例）
export { Add, Menu, Notifications, Search } from '@vicons/ionicons5'
```

### 4. 布局体系

```
┌─────────────────────────────────────────────────────────────┐
│ NavBar（全站统一顶栏，h-14，sticky top-0）                     │
│  [汉堡] Blog  [搜索框............]  [写] [铃] [头像/登录]      │
├───────────────┬─────────────────────────────────────────────┤
│ SideMenu      │  Content（router-view）                      │
│ w-52 白底     │  max-w-5xl mx-auto px-4 py-6                 │
│ 分组菜单       │                                             │
├───────────────┴─────────────────────────────────────────────┤
│ Footer：Sca 博客 · 企业级一体化智能管理平台示例（text-xs）      │
└─────────────────────────────────────────────────────────────┘
```

- 公开两栏（`PublicLayout`）：左侧扁平菜单（首页/订阅/关注/收藏/历史）
- 个人主页（`DashboardLayout`）：左侧两级分组菜单（个人资料/修改密码/内容管理/系统管理）
- 独立布局页（`meta.showSideMenu=false`）：仅顶栏 + 内容（详情/作者主页/消息）
- 折叠：汉堡切换 `sidebarCollapsed`，折叠时侧栏隐藏、内容占满

## 路由总表

| 路由 path | name | 布局 | 页面 | 说明 |
|-----------|------|------|------|------|
| `/` | Home | Public 两栏 | 首页 | 文章卡片流 + 排序 |
| `/follows` | Follows | Public 两栏 | 关注 | 关注流 |
| `/favorites` | Favorites | Public 两栏 | 收藏 | 我的收藏（游客空态引导） |
| `/history` | History | Public 两栏 | 历史 | 浏览历史（游客空态引导） |
| `/search?q=` | Search | Public 两栏 | 搜索 | 全文检索结果 |
| `/articles/:id` | ArticleDetail | 独立 | 文章详情 | 三栏：目录+正文+评论 |
| `/users/:id` | AuthorProfile | 独立 | 作者主页 | 作者信息卡 + 文章流 |
| `/messages` | Messages | 独立 | 消息通知 | 站内信列表 |
| `/login` | Login | 独立 | 登录/注册 | 渐变背景居中卡片 |
| `/dashboard/profile` | Dashboard-profile | Dashboard | 个人资料 | 动态路由 |
| `/dashboard/password` | Dashboard-password | Dashboard | 修改密码 | 动态路由 |
| `/dashboard/articles` | Dashboard-articles | Dashboard | 我的文章 | 动态路由 |
| `/dashboard/drafts` | Dashboard-drafts | Dashboard | 草稿箱 | 动态路由 |
| `/dashboard/write` | Dashboard-write | Dashboard | 撰写文章 | 动态路由（?id= 编辑） |
| `/dashboard/favorites` | Dashboard-favorites | Dashboard | 我的收藏 | 动态路由 |
| `/dashboard/likes` | Dashboard-likes | Dashboard | 我的点赞 | 动态路由 |
| `/dashboard/comments` | Dashboard-comments | Dashboard | 我的评论 | 动态路由 |
| `/dashboard/follows` | Dashboard-follows | Dashboard | 我的关注 | 动态路由 |
| `/dashboard/history` | Dashboard-history | Dashboard | 浏览历史 | 动态路由 |
| `/dashboard/stats` | Dashboard-stats | Dashboard | 数据统计 | ADMIN 动态路由 |
| `/dashboard/monitor` | Dashboard-monitor | Dashboard | 服务器监控 | ADMIN 动态路由 |
| `/dashboard/users` | Dashboard-users | Dashboard | 用户管理 | ADMIN 动态路由 |
| `/dashboard/article-audit` | Dashboard-article-audit | Dashboard | 文章审核 | ADMIN 动态路由 |
| `/dashboard/comment-audit` | Dashboard-comment-audit | Dashboard | 评论审核 | ADMIN 动态路由 |
| `/:pathMatch(.*)*` | NotFound | 兜底 | 重定向 `/` | |

> `/dashboard/*` 由 `buildDashboardChildren` 按后端菜单动态生成，path 为完整 `/dashboard/xxx` 的相对部分；上表为后端菜单约定值。

## 页面设计

### 1. 首页（Home）

```
┌─────────────────────────────────────────────┐
│ 文章                    [最新|最热]          │ ← n-radio-group
├─────────────────────────────────────────────┤
│ ┌─────────────────────────────────────────┐ │
│ │ [头像] 作者名           （作者区→作者主页）│ │
│ │ 标题（新标签页开详情）                    │ │
│ │ 摘要 one-line                            │ │
│ │ 🕓 时间  👁 阅读  👍赞  ⭐藏  💬评论     │ │
│ └─────────────────────────────────────────┘ │
│ ┌─────────────────────────────────────────┐ │
│ │ ...上一卡片                               │ │
│ └─────────────────────────────────────────┘ │
│ 加载中... / — 没有更多内容了 —                │
└─────────────────────────────────────────────┘
```

- 组件：`ArticleCard`（美化：阴影 `--shadow-card`、hover `--shadow-hover` + 上浮 `translateY(-1px)`）、`n-radio-group`、`n-empty`
- 图标：`TimeOutline`/`EyeOutline`/`ThumbsUpOutline`/`StarOutline`/`ChatbubbleOutline`（统一经 `icons.ts`）
- 交互：卡片分区点击保持不变；排序切换保留

### 2. 关注 / 收藏 / 历史（Follows / Favorites / History）

```
┌─────────────────────────────────────────────┐
│ 关注                                        │
├─────────────────────────────────────────────┤
│ 已登录：文章卡片流（Space 复用 ArticleCard）  │
│ 未登录：n-empty "登录后查看关注内容" + 登录按钮│
└─────────────────────────────────────────────┘
```

- 三页结构一致，仅标题与数据源不同；未登录空态统一 `n-empty` + 引导登录按钮
- 图标：`PeopleOutline`/`StarOutline`/`TimeOutline`

### 3. 搜索（Search）

```
┌─────────────────────────────────────────────┐
│ 搜索「keyword」            共 N 条结果       │
├─────────────────────────────────────────────┤
│ 骨架屏（首屏 4 张）                          │
│ ┌─────────────────────────────────────────┐ │
│ │ 标题（<mark> 高亮命中词）                 │ │
│ │ 摘要 line-clamp-2（高亮）                │ │
│ │ 阅读 × 点赞 × 时间                        │ │
│ └─────────────────────────────────────────┘ │
│ — 没有更多内容了 —                            │
└─────────────────────────────────────────────┘
```

- 高亮样式：`search-highlight`（浅黄底 `#fde68a` + 深棕字）保留，迁入全局样式
- 结果卡片与首页卡片视觉统一（圆角/边框/阴影一致）

### 4. 文章详情（ArticleDetail）

```
┌─────────────────────────────────────────────────────────────┐
│ ← 返回列表                                                    │
│ 标题（text-1, text-2xl font-bold）                            │
│ [头像] @authorId / 发布于 xx / 阅读 xx                        │
├──────────────┬──────────────────────────────┬────────────────┤
│ 目录 TocNav   │  Markdown 正文（max-w-760px） │  评论面板       │
│ sticky 88px   │  ─────────────────          │  sticky 88px    │
│ 左侧竖线       │  赞 N    收藏 N              │                 │
├──────────────┴──────────────────────────────┴────────────────┤
│ 窄屏：目录/评论折叠为抽屉，右下角悬浮目录按钮（teal→indigo）      │
└─────────────────────────────────────────────────────────────┘
```

- **修复视觉割裂**：详情页 scoped 样式中的 teal `#0d9488`（头像底/作者名/目录按钮）统一改为品牌 indigo，与全站一致
- 目录按钮：`n-button` 圆形 primary，右下角悬浮；窄屏抽屉化保持现行为
- 组件：`ArticleMarkdown`、`TocNav`、`CommentPanel`

### 5. 作者主页（AuthorProfile）

```
┌─────────────────────────────────────────────┐
│ ┌─────────────────────────────────────────┐ │
│ │ [头像72] 昵称                [关注/已关注]│ │
│ │          @username                     │ │
│ │          简介（可选）                    │ │
│ │ 关注 N  粉丝 N  已加载文章 N             │ │
│ └─────────────────────────────────────────┘ │
│ 文章                                        │
│ 卡片流（ArticleCard 复用）                   │
└─────────────────────────────────────────────┘
```

- 作者信息卡：白底圆角卡 + 头像 + 统计区（底部细分隔线）；关注按钮 `n-button` primary/默认切换

### 6. 消息通知（Messages）

```
┌─────────────────────────────────────────────┐
│ 消息通知 [N条未读]              [全部已读]    │
├─────────────────────────────────────────────┤
│ [头像] 昵称 评论了你的文章《xx》   ●未读红点  │
│        时间                                  │
│ [头像] ...（已读灰底 / 未读浅蓝底）           │
│ 加载更多 / 没有更多了                          │
└─────────────────────────────────────────────┘
```

- 未读/已读底色对比保留（浅蓝 vs 白），hover 加深；点击先标记已读再跳转

### 7. 登录 / 注册（Login）

```
┌─────────────────────────────────────────────┐
│            （渐变底 indigo→violet）           │
│   ┌───────────────────────────────┐         │
│   │        个人博客                │         │
│   │   登录后开启完整的博客体验      │         │
│   │ 账号 [  □person ]              │         │
│   │ 密码 [  □lock ]                │         │
│   │ 验证码 [  □image ][图片]       │         │
│   │ [ ] 7天免登录                   │         │
│   │   [    登 录    ] primary 块级  │         │
│   │ 还没有账号？ 立即注册 →         │         │
│   └───────────────────────────────┘         │
└─────────────────────────────────────────────┘
```

- 保留渐变背景 + 居中卡片（已是成熟视觉，微调：卡片阴影 `--shadow-pop`、圆角 `--radius-lg`）
- 图标：`PersonOutline`/`LockClosedOutline`/`ImageOutline`

### 8. 个人资料（Profile）

```
┌─────────────────────────────────────────────┐
│ 个人资料                                     │
│ ┌─────────────────────────────────────────┐ │
│ │ [头像72] 头像上传依赖文件服务，接入后开放   │ │
│ │ 昵称 [      ]                           │ │
│ │ 用户 ID [ 只读 ]                        │ │
│ │ 性别（置灰 radio）待后端扩展              │ │
│ │ 出生日期（置灰 date-picker）待后端扩展     │ │
│ │ 个人简介 [ textarea 2-5 行 ]            │ │
│ │                          [ 保存 ]        │ │
│ └─────────────────────────────────────────┘ │
└─────────────────────────────────────────────┘
```

- 表单卡片化：`n-card` 包裹，`n-form-item` 统一 label 顶部；保存按钮右下 primary

### 9. 修改密码（Password）

- 结构同个人资料：`n-card` + 旧密码/新密码/确认新密码 三个 `n-form-item`（password 输入框，`show-password-on=click`）+ 底部保存
- 校验：新密码 8-32 位、两次一致（前端校验）

### 10. 我的文章 / 我的收藏 / 我的点赞 / 我的评论 / 我的关注 / 浏览历史（列表型）

统一"列表卡片"设计：

```
┌─────────────────────────────────────────────┐
│ 我的文章                    [写文章]（可选） │
├─────────────────────────────────────────────┤
│ ┌─────────────────────────────────────────┐ │
│ │ 标题                        [状态tag]   │ │
│ │ 摘要 one-line              [编辑][删除]  │ │
│ │ 🕓发布  👁阅读  💬评论  👍赞  ⭐藏       │ │
│ └─────────────────────────────────────────┘ │
│ n-pagination（底部居中，超过一页显示）        │
└─────────────────────────────────────────────┘
```

- 列表行卡片化：白底圆角卡 + 主信息 + 右侧操作按钮组；状态用 `n-tag`（已发布 success / 草稿 default / 待审核 warning）
- 分页统一 `n-pagination`，空态统一 `n-empty`

### 11. 撰写/编辑文章（Write）

```
┌─────────────────────────────────────────────┐
│ 撰写文章                    （编辑态：编辑文章）│
│ ┌─────────────────────────────────────────┐ │
│ │ 标题 [            ]  size=large          │ │
│ │ 摘要 [            ]  maxlength=512       │ │
│ │ Markdown 正文（textarea autosize 12-30行）│ │
│ │                          [保存草稿][发布] │ │
│ └─────────────────────────────────────────┘ │
└─────────────────────────────────────────────┘
```

- 保持 `n-card` 包裹；发布按钮 primary、保存草稿 secondary；后续可升级为 Markdown 双栏编辑器（非本变更范围）

### 12. 数据统计（Stats）

```
┌─────────────────────────────────────────────┐
│ 数据统计                    [今天|近7天|近30天]│
│ ┌──────┐ ┌──────┐ ┌──────┐                  │
│ │ 用户数│ │ 在线 │ │ 新增文章│  （3 卡）       │
│ │  123 │ │  12  │ │   8  │                  │
│ └──────┘ └──────┘ └──────┘                  │
│ 文章统计                                     │
│ ┌────┐ ┌────┐ ┌────┐ ┌────┐ ┌────┐ ┌────┐  │
│ │总数 │ │已发布│ │待审│ │草稿│ │点赞│ │收藏│  │
│ └────┘ └────┘ └────┘ └────┘ └────┘ └────┘  │
└─────────────────────────────────────────────┘
```

- 统计卡片：白底圆角卡 + 大数字（`n-text` 3xl bold）+ 标签；保留各卡强调色（indigo/green/amber 等）
- 时间范围 `n-radio-group` 保留

### 13. 服务器监控（Monitor）

```
┌─────────────────────────────────────────────┐
│ 服务器监控                  [刷新]（可选）    │
│ ┌─────────────────────────────────────────┐ │
│ │  ECharts 实时曲线（CPU/内存/磁盘）        │ │
│ │  底部：告警列表（n-list）                │ │
│ └─────────────────────────────────────────┘ │
└─────────────────────────────────────────────┘
```

- 保留 `vue-echarts` 可视化；容器白底圆角卡；WebSocket 实时刷新机制不变

### 14. 用户管理 / 文章审核 / 评论审核（ADMIN 列表型）

```
┌─────────────────────────────────────────────┐
│ 用户管理                    [搜索框]          │
│ ┌─────────────────────────────────────────┐ │
│ │ [头像] 昵称        [状态tag]   [踢下线]   │ │
│ │        @username · 关注 · 粉丝          │ │
│ └─────────────────────────────────────────┘ │
│ 共 N 条      < 1 2 3 >（n-pagination）       │
└─────────────────────────────────────────────┘
```

- 与列表型页面（§10）统一：行卡片 + 状态 tag + 操作按钮 + 分页

## Decisions

| 决策 | 选择 | 替代方案 | 理由 |
|------|------|---------|------|
| 图标集 | 全程保持 `@vicons/ionicons5` | 引入 `@vicons/ant-design`/`material` 等 | 已装且风格统一；混用多套图标集造成视觉割裂，违背"统一"目标 |
| 主色 | indigo `#6366f1` 全站统一，详情页 teal 改 indigo | 保留详情页 teal 作强调 | 详情页 teal 与全局 indigo 冲突是明显视觉 bug，统一后品牌感更强 |
| token 落地 | UnoCSS 预设 + `themeOverrides` 双通道 | 仅改 themeOverrides | 页面原子类（颜色/圆角/阴影）依赖 UnoCSS token，双通道才能全站一致 |
| 页面结构 | 保持现有路由与布局，仅美化 | 重排路由/改布局 | 结构与功能已验证可用，视觉变更不引入结构回归风险 |
| 图标引用 | 新增 `components/icons.ts` 统一出口 | 保持散落 import | 集中管理便于换图标集/审计，符合"禁止散落导入"规范 |

## Risks / Trade-offs

- [UnoCSS 预设未初始化] → 若 `packages/uno-preset` 尚未产出 token，先在 `uno.config.ts` 内联定义设计 token，待预设就绪后迁移
- [动态路由页名与后端菜单不一致] → 路由总表为约定值，实现时以后端 `sys_menu` 实际 path 为准，仅美化不新增路由
- [改动面广（约 24 个页面）] → 按"设计系统 → 布局/通用组件 → 公开页 → dashboard 页"分批提交，每批自检视觉一致性
- [scoped 样式残留硬编码色值] → 逐页清理，运行时可先局部替换主色，再统一收口到 token

## Migration Plan

1. 先落地设计 token（`uno-preset` + `themeOverrides`），全站主色/圆角/阴影即刻生效
2. 再统一图标（`icons.ts` + 清理散落 import）
3. 逐页美化（公开页 → dashboard → 独立布局页），每页核对路由总表与线框图
4. 全站回归：`pnpm typecheck` + `pnpm build` + 浏览器走查关键路径（首页/详情/登录/dashboard）

## Open Questions

- 服务器监控页是否本变更一并美化，还是依赖后续 WebSocket 数据就绪后单独处理？（不影响其他页面，可延后）
- 是否需要在 `router/index.ts` 为 Dashboard 子路由补充 `meta.icon`（供菜单图标高亮）——当前菜单图标已由后端下发，倾向不重复维护