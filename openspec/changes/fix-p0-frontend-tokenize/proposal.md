## Why

前端 `packages/uno-preset` 已定义基础设计 Token（品牌色/文本/中性色/圆角/阴影），但存在两大问题：
1. **A-P1-03 功能色 Token 缺失**：点赞色、删除深红色、登录页渐变、统计卡背景色、边框色等业务高频功能色未在 designTokens 中登记，页面只能硬编码 hex
2. **A-P0-03 硬编码颜色泛滥 60+ 处**：CommentPanel/ArticleMarkdown/TocNav/Login/ArticleDetail 等组件大量写死 `#a1a1aa`、`#e4e4e7`、`#71717a`、`#6366f1`、`#7c3aed`、`#f59e0b`、`#ef4444` 等值，设计 Token 架空，后续改主题/暗黑模式无法联动

两项存在强依赖（spec.md L52-L54）：必须先补 Token 再批量替换，否则替换时缺目标 class 直接编译失败。合并为一个 Change 避免多 Change 循环依赖。

## What Changes

- **第一步（A-P1-03）**：在 `@sca/uno-preset` 的 designTokens 中补全功能色语义 Token（点赞 like / 删除深 danger-deep / 登录渐变 login-gradient / 统计卡 stat-card-bg / 边框 border），命名与既有品牌 Token 对齐（text-brand / bg-card 风格），写 TypeScript 类型 + CSS var 双导出避免 UnoCSS parse 不到
- **第二步（A-P0-03）**：全量扫描 vue/ts 文件硬编码 hex/rgba，按色值分组映射到对应 Token（可接受等价 HSL/hex 近似，pixelmatch ≤3%），替换为 UnoCSS 原子 class 或 CSS var 引用，删除废定义
- **质量门禁**：vue-web-ui 目录执行 pnpm install → pnpm build → pnpm type-check，0 error
- **回写 checklist**：A-P1-03 / A-P0-03 两行状态 ✅、工时 0.3d + 2d、认领人 Trae、真实 commit hash、Change 名

## Capabilities

### New Capabilities

- **功能色语义 Token**：`text-like` / `bg-like` / `text-danger-deep` / `bg-danger-deep` / `bg-login-gradient` / `text-stat-card` / `bg-stat-card` / `border-neutral-border` 等新 Token 全局可用
- **CSS var 双导出**：`--like-color` / `--danger-deep-color` / `--login-gradient-start` / `--login-gradient-end` / `--stat-card-bg` / `--stat-card-text` 等 CSS 变量同时注入，供 scoped style / :root 引用

### Modified Capabilities

- `@sca/uno-preset`：designTokens 扩展功能色段 + 新增 `preflight` 注入 CSS 变量到 :root
- 60+ vue/ts 文件：硬编码 hex/rgba → UnoCSS 原子类 / CSS var 引用

## Impact

- `vue-web-ui/packages/uno-preset/src/index.ts`：designTokens 扩展 + CSS var 注入 preflight
- `vue-web-ui/src/components/CommentPanel.vue`：17 处硬编码替换
- `vue-web-ui/src/components/ArticleMarkdown.vue`：scoped style 全硬编码替换
- `vue-web-ui/src/components/TocNav.vue`：7 处硬编码替换
- `vue-web-ui/src/views/ArticleDetail.vue`：7 处硬编码替换
- `vue-web-ui/src/views/Login.vue`：渐变终点 `#7c3aed` → token
- `vue-web-ui/src/**`：全量 60+ 处 hex/rgba 批量替换

## Non-goals

- 不新增 UI 库、不改 Naive UI themeOverrides 结构（仅同步新增 token 值如需要）
- 不做暗黑模式切换（仅准备好 CSS var 基础）
- 不改 ArticleMarkdown.vue 的 mdBody 内 markdown 代码高亮专用色（属 A-P2-05 后续单独处理，允许保留 ≤5 处）
- 不改页面交互逻辑、路由结构、接口契约

## Affected modules

- `vue-web-ui/packages/uno-preset/**`
- `vue-web-ui/src/components/**`（CommentPanel / ArticleMarkdown / TocNav / NavBar / ArticleCard 等）
- `vue-web-ui/src/views/**`（Login / ArticleDetail / Home / Search / dashboard/* 等）
- `openspec/specs/project-audit-issues/issues-checklist.md`（A-P1-03 / A-P0-03 两行回写）
