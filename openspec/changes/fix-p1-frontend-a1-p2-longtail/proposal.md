# Change P1 Proposal: fix-p1-frontend-a1-p2-longtail

## 1. Why

本 Change 打包 4 条前端样式长尾（A-P1-04 + A-P2-01/02/05），是 A 类样式最后一批：**Markdown 正文独立于设计体系、z-index 无 token、空态间距不统一、搜索高亮色未登记**。

| ID | 现状（探查证据） | 影响 |
|---|---|---|
| A-P1-04 | `ArticleMarkdown.vue` 约 160 行 scoped CSS 全硬编码（:147-309，含 hljs 代码块配色）；项目无 markdown.scss；主题切换（dark）时正文/代码块不响应 | Markdown 正文、代码高亮与设计体系脱节，dark 主题下文章详情视觉异常 |
| A-P2-01 | 全站 z-index 仅剩 1 处 `z-20`（grep 统计：z-20 ×1，z-10/25/30 已随布局重构消失）；uno-preset 无 zIndex 键 | 层级无 token 约束，未来新增浮层时无语义可依（现状已近自愈，需 token 化 + 防回退） |
| A-P2-02 | 空态 `py-16` 9 处（Drafts/MyArticles/Manage/MyComments/Favorites/Follows/History/Likes/Home）+ `py-24` 1 处（ArticleDetail:279）；无空态语义通道 | 空态间距无统一语义，大/小空态无区分 |
| A-P2-05 | `src/assets/global.css` `.search-highlight` 硬编码 `background:#fde68a; color:#92400e`；uno-preset 无 search-highlight token | 高亮色脱离设计 Token，改主题需手工改 global.css |

## 2. What Changes

### 2.1 A-P1-04 Markdown 主题化
**新建：`vue-web-ui/packages/ui/src/styles/markdown.scss`**
- 正文：font-size 16px（body-lg）/ line-height 1.7 / 段落间距 1rem
- 标题链：h1 32px / h2 24px / h3 20px / h4 16px（对应 N2 已注册的 fontSize token）
- 配色全部走 CSS var（`var(--color-text1/2/3)`、`var(--color-card)`、`var(--color-border)` 等，Change I 已注入 :root）
- dark 主题：依赖全局 `:root.dark` 或 `[data-theme=dark]` 选择器覆盖（需跟随项目现有 dark 实现方式，探查确认）
- hljs：代码块底色/文字/关键字/字符串/注释 5 类色登记到 token（`--color-code-bg`、`--color-code-keyword` 等新 token，uno-preset 注册）

**修改：`vue-web-ui/src/components/ArticleMarkdown.vue`**
- 删除 160 行 scoped 硬编码样式，`<style>` 改为 `@import` / 引入 markdown.scss（scoped 保留最小结构样式或改全局引入）

### 2.2 A-P2-01 zIndex token
**修改：`vue-web-ui/packages/uno-preset/src/index.ts`**
- theme.zIndex（UnoCSS 语义）：`{ modal: 1000, dropdown: 500, nav: 100, footer: 10, default: 1 }`（UnoCSS `z-modal`/`z-nav` 原子类自动生成）
- 全站仅 1 处 `z-20`（找位置）→ 按语义替换（NavBar 顶栏 → `z-nav`）

### 2.3 A-P2-02 空态语义化
**修改：`vue-web-ui/packages/uno-preset/src/index.ts`**
- shortcuts 新增：`empty-page`（`py-24 flex flex-col items-center`）、`empty-card`（`py-12 flex flex-col items-center`）
**修改：10 处 n-empty**：大面积空态（列表页）→ `empty-page`；卡片内空态 → `empty-card`；替换 `py-16`/`py-24`

### 2.4 A-P2-05 搜索高亮 token
**修改：`vue-web-ui/packages/uno-preset/src/index.ts`**
- designTokens.colors 新增 `search-highlight-bg: '#fde68a'`、`search-highlight-text: '#92400e'`（或等价语义名），buildColorVarsCSS 自动生成 `--color-search-highlight-bg/text`
**修改：`vue-web-ui/src/assets/global.css`**
- `.search-highlight` 改 `background: var(--color-search-highlight-bg); color: var(--color-search-highlight-text);`

## 3. Capabilities

- Markdown 正文/代码块接入设计 Token，dark 主题可响应
- z-index 语义 token 化（z-modal/z-dropdown/z-nav/z-footer/z-default）
- 空态间距统一语义通道（empty-page/empty-card）
- 搜索高亮色登记 Token，改主题一处生效

## 4. Impact / 兼容性

- markdown.scss 引入方式需确认 ArticleMarkdown 的 `<style>` 结构（scoped 样式删除后，全局类名 `md-body` 依赖 scoped 属性隔离——需保持 or 加前缀，执行时确认）
- zIndex 注册后 `z-20` 等数值类仍可用（兼容旧代码），仅新代码用语义类
- 搜索高亮色值不变（等价 token 化），视觉零变化

## 5. Non-Goals

1. ❌ 不改 markdown-it 渲染逻辑 / DOMPurify 白名单（B-P2-14 已闭环）
2. ❌ 不新建 EmptyState.vue 组件（10 处 n-empty 用 shortcuts 语义类即可，避免组件化过度设计）
3. ❌ 不引入暗黑模式切换开关（本项目暂未实现 dark 切换，仅保证 CSS var 可响应 `[data-theme=dark]` 挂载）
4. ❌ 不处理 hljs 语言包扩展（维持现有 14 语言）