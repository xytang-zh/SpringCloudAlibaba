# Change N2 Design: fix-p1-frontend-a1-style-unify

## Context

### 前端红线
1. 禁止硬编码色值；新 token 先注册 uno-preset 再引用（顺序敏感）
2. TS strict 0 any；分支 `{}` 大括号
3. 禁止新增 npm 包
4. 视觉等价替换：截图对比无明显色差/布局崩坏

### 现状证据（探查 file:line）

| 问题 | 文件 | 锚点 |
|---|---|---|
| A-P1-01 | `src/views/comment/MyComments.vue:51`、`comment/Manage.vue:86`、`article/Drafts.vue:64`、`home/Follows.vue:73`、`monitor/Monitor.vue:438` | n-card `content-style="16px"` |
| A-P1-01 | `src/views/Login.vue:345` | scoped `padding: 40px` |
| A-P1-01 | `src/views/ArticleDetail.vue:314/466/473` | scoped `1.5rem 2rem 4rem` 等 |
| A-P1-02 | `src/components/NavBar.vue:7`、`src/components/ArticleCard.vue:156`、`src/views/comment/Manage.vue:92` | `!p-0` important 变体 |
| A-P1-05 | `packages/uno-preset/src/index.ts:13-59` | designTokens 无 fontSize |
| A-P1-05 | `text-sm` 24 处/14 文件（Search 5、Login 4、AuthorProfile 3、Stats 2…） | 硬编码字号类 |
| A-P1-05 | `src/views/ArticleDetail.vue:351/377/382/392` | scoped 裸 font-size |
| A-P1-06 | 7 处 `mt-4 flex justify-center`（Drafts:81/MyArticles:113/MyComments:65/Manage:119/Likes:45/Favorites:45/Follows:89）+ 2 处 `mt-3 flex justify-end`（Monitor:489/OperationLog:127） | 分页 wrapper |
| A-P2-03 | `src/views/ArticleDetail.vue:438` `@media (max-width: 1023px)`、`:471` `(max-width: 767px)` | 硬编码断点 |
| A-P2-04 | `src/layouts/DashboardLayout.vue`（76 行，无 style 块） | 已修复 |

### uno-preset 结构（packages/uno-preset/src/index.ts）
- `:13-59` designTokens（colors/borderRadius/boxShadow/spacing）
- `:61-94` buildColorVarsCSS → `:root { --color-* }`
- `:96-101` preflight（layer base 注入 CSS var）
- `:103-108` shortcuts（card/card-hover/page-title/section-title）
- `:110-121` rules（text-ellipsis-\d+）
- `:123-131` unoPreset() 返回 theme/preflights/shortcuts/rules
- `uno.config.ts:11-17` presetUno + presetAttributify + unoPreset 顺序加载

## Goals
- **G1**：uno-preset 新增 fontSize/screens 语义 token（+ padding shortcuts）
- **G2**：字号 24+ 处硬编码替换为语义类
- **G3**：padding 代表性页面统一语义通道
- **G4**：按钮 size 显式化 + `!p-0` 核查
- **G5**：分页 wrapper 间距统一
- **G6**：ArticleDetail 两处 @media 断点 token 化
- **G7**：空 style 块全项目核查清零

## Decisions

### D1: fontSize 语义值采用「语义名 + 像素」双轨
`text-body: 14px`（≈原 text-sm）、`text-body-lg: 16px`、`text-h1: 32px`、`text-h2: 24px`、`text-h3: 20px`、`text-small: 12px`。shortcuts 的 page-title/section-title 改为引用这些 token（`text-h2 font-semibold` / `text-h3 font-medium`），保证标题体系一致。

### D2: screens 用 Tailwind 标准四级
`sm 640 / md 768 / lg 1024 / xl 1280`。ArticleDetail :438 的 1023px 断点 → 拆为 `md:` 组合（内容区 2 栏改 1 栏 = `md:flex-col` 之类）；:471 的 767px → `lg:` 与 `md:` 前缀。改前先读该 scoped 块的完整上下文，保证视觉等价。

### D3: padding 语义走 shortcuts 而非新 token
新增 shortcuts：`card-p4`（`p-4`）、`card-p3`（`p-3`）、`card-p2`（`p-2`）。n-card 的 `content-style` 是 prop 字符串（非 class），无法直接用原子类 —— 处理方式：**content-style 只保留间距值字符串**（统一为 `'16px'`/`'12px'`/`'8px'` 三档），scoped CSS 裸 padding 改 Uno class。即「content-style 统一到 3 档数值 + class 层用语义类」双通道对齐。

### D4: `!p-0` 三处逐个核查
- NavBar.vue:7（顶栏图标区覆盖容器 padding）：保留 `!p-0` 并加注释说明必须覆盖父级 padding
- ArticleCard.vue:156 / Manage.vue:92：读上下文，若可通过结构调整去掉 `!` 则改；否则保留 + 注释（不强行重构，避免视觉回归）

### D5: 分页 wrapper 只统一间距，不动布局
7 处居中已对，2 处右对齐已对——仅把 `mt-4`/`mt-3` 统一为 `mt-4`（列表场景）与 `mt-3`（管理场景）两档并加注释。不动 justify。

### D6: 替换顺序严格「先 token 后引用」
步骤：① 改 uno-preset（fontSize/screens/shortcuts）→ ② `pnpm build` 验证 token 生成 → ③ 批量替换页面原子类 → ④ 再 build + 截图对比首页/详情/登录/后台 4 张。若顺序颠倒，UnoCSS 扫描不到新 class 会静默跳过导致样式丢失（Change I 教训）。

## 三章两拍验收

### 三章（静态断言）
- 章 1：`grep -n "fontSize\|screens" vue-web-ui/packages/uno-preset/src/index.ts` 命中；shortcuts 含 card-p4/card-p3/card-p2
- 章 2：`grep -rn "text-sm\|text-lg\b" vue-web-ui/src --include="*.vue"` 计数为 0（或仅剩白名单注释处）；`grep -rn "max-width: 1023px\|max-width: 767px" vue-web-ui/src` 为 0
- 章 3：`grep -rn "<style" vue-web-ui/src --include="*.vue"` 无空块

### 两拍（截图对比，对齐 Change I A-P0-03 验收方式）
- 拍 1：`pnpm dev` 起前端，Playwright 截图首页/文章详情/登录/个人后台 4 张，与基线对比 pixelmatch ≤ 3%（允许字号 2px 收窄的等效差异，不允许布局崩坏）
- 拍 2：浏览器 1024px / 768px 两断点缩放详情页，确认响应式布局与修复前一致（2 栏↔1 栏切换点在 1024px 而非 1023px，±1px 无感知差异）

### 冲突文件提示
- NavBar.vue / ArticleDetail.vue / DashboardLayout.vue 同时被 N1 触碰（N1 改 NavBar 登出、DashboardLayout 登出；本 Change 改 NavBar 字号、ArticleDetail 断点）。**执行与提交分开**：N1 先提交 → N2 再提交，或同一文件内改动集中由单一 subagent 完成，提交时 `git add` 精确选择。