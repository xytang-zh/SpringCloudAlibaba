# Change P1 Design: fix-p1-frontend-a1-p2-longtail

## Context

### 前端红线
1. 禁止硬编码色值（新色先 uno-preset 注册再引用）
2. TS strict 0 any；分支 `{}`
3. 禁止新增 npm 包
4. 视觉等价替换（截图对比）

### 现状证据（探查 file:line）

| 问题 | 文件 | 锚点 |
|---|---|---|
| A-P1-04 | `src/components/ArticleMarkdown.vue` | `:9-25` 依赖（markdown-it/hljs/DOMPurify）、`:113-122` sanitize 白名单、`:142` v-html、`:147-309` scoped 硬编码样式 |
| A-P2-01 | 全站 | `z-20` ×1 处（grep 统计）；uno-preset 无 zIndex |
| A-P2-02 | 10 处 n-empty | `py-16` ×9（Drafts:78/MyArticles:110/Manage:117/MyComments:63/Favorites:43/Follows:86/History:75/Likes:43/Home:48）+ `py-24` ×1（ArticleDetail:279） |
| A-P2-05 | `src/assets/global.css` | `.search-highlight { background:#fde68a; color:#92400e }` |
| A-P2-05 | `packages/utils/src/search.ts` | `:34-46` renderHighlight 输出 `<mark class="search-highlight">` |

### uno-preset 结构（N2 将扩展 fontSize/screens，本 Change 继续扩展 zIndex/colors）
- designTokens.colors（:13-59）→ buildColorVarsCSS（:61-94 生成 `--color-*`）→ preflight 注入（:96-101）
- shortcuts（:103-108）→ unoPreset() 返回 theme/preflights/shortcuts/rules（:123-131）

### ArticleMarkdown scoped 样式现状需执行时读全
`<style scoped lang="scss">` 内约 160 行：`.md-body` 正文排版 + hljs 代码块配色。执行时先读 :147-309 全文，逐块映射到 markdown.scss。

## Goals
- **G1**：markdown.scss 主题化（正文/标题/代码 3 类 token 化）
- **G2**：zIndex token 注册 + 全站 z-* 语义替换
- **G3**：空态语义 shortcuts + 10 处替换
- **G4**：搜索高亮 token 化

## Decisions

### D1: markdown.scss 放 `packages/ui/src/styles/`（共享包）
交接文档建议路径。但 ArticleMarkdown 在 `vue-web-ui/src/`（根应用），import 共享包路径 `@sca/ui/styles/markdown.scss` 需确认包导出（packages/ui 的 package.json exports / 或直接相对路径引入）。**执行时优先确认 packages/ui 是否已导出 styles 目录；若无则放 `vue-web-ui/src/assets/markdown.scss`（根应用资产目录，与 global.css 同级），避免共享包导出改造**。两条路都符合「一个全局样式文件」规范。

### D2: scoped → 全局的隔离策略
`.md-body` 类名唯一（仅 ArticleMarkdown 使用），scoped 转全局样式安全（有属性选择器丢失风险：scoped 会加 `[data-v-xxx]`，转全局后样式可能影响其他组件——但 `.md-body` 前缀唯一，无冲突）。**执行决策：markdown.scss 内所有选择器以 `.md-body` 前缀开头**，保证隔离。

### D3: hljs 色登记 6 类 token
`--color-code-bg`（代码块底）、`--color-code-text`（默认文字）、`--color-code-keyword`、`--color-code-string`、`--color-code-comment`、`--color-code-number`。uno-preset designTokens.colors 注册（buildColorVarsCSS 自动生成 var）。取值从现有 scoped 样式提取（等价替换，不改变视觉）。

### D4: dark 响应方式
项目无 dark 切换机制（探查确认无 data-theme 切换逻辑），markdown.scss 直接引用 `var(--color-*)`（light 值），并预留 `[data-theme='dark'] .md-body` 覆盖块（值取 token 的 dark 版或注释说明待主题系统接入）。**不新增切换开关**（Non-Goals）。

### D5: zIndex 语义映射
UnoCSS theme.zIndex 注册 `modal:1000 / dropdown:500 / nav:100 / footer:10 / default:1`。全站 1 处 `z-20`：定位后按语义替换（预期 NavBar 顶栏 → `z-nav`）。

### D6: 空态三档语义
- `empty-page`（大面积页面空态）：`py-24 flex flex-col items-center` —— 列表页空态
- `empty-card`（卡片内空态）：`py-12 flex flex-col items-center` —— 有外层容器时
- 10 处映射：列表页 9 处（内容区空）→ `empty-page`；ArticleDetail:279（评论区空态，卡片内）→ `empty-card`

## 三章两拍验收

### 三章（静态断言）
- 章 1：`ls vue-web-ui/src/assets/markdown.scss`（或 packages/ui 路径）存在；`grep -c "var(--color-" vue-web-ui/src/assets/markdown.scss` ≥ 8；ArticleMarkdown.vue scoped 内 `#` 硬编码色 0
- 章 2：`grep -n "zIndex" vue-web-ui/packages/uno-preset/src/index.ts` 命中；`grep -rn "z-[0-9]" vue-web-ui/src --include="*.vue"` 0 命中（或仅剩注释）
- 章 3：`grep -n "empty-page\|empty-card" vue-web-ui/packages/uno-preset/src/index.ts` 命中；`grep -rn "py-16\|py-24" vue-web-ui/src --include="*.vue"` 0 命中；`grep -n "search-highlight" vue-web-ui/src/assets/global.css` 命中且含 `var(--color-search-highlight`

### 两拍（截图）
- 拍 1：文章详情页（含代码块）截图对比修复前，无布局崩坏/色差（代码高亮配色应一致）
- 拍 2：搜索页命中高亮截图，黄色高亮与修复前一致

## 门禁
- `cd vue-web-ui && pnpm typecheck`（0 error）+ `pnpm build`（成功）
- 与 N2 顺序：N2 先提交（fontSize/screens），P1 后执行（zIndex/colors）——uno-preset 同文件，避免并发冲突

## 冲突文件提示
- `packages/uno-preset/src/index.ts`：N2 也改（fontSize/screens）——**必须 N2 提交后再执行本 Change**
- `src/components/ArticleMarkdown.vue`：无其他 Change 触碰