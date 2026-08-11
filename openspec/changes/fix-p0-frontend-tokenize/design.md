## Context

前端视觉设计 Token 已落地（`@sca/uno-preset` designTokens）：
- 品牌：`brand.DEFAULT/hover/pressed/bg`
- 语义：`success/warning/error/info`
- 中性：`neutral.text1/text2/text3/border/border-light/page/card`
- 圆角/阴影/间距：已定义

但业务功能色（点赞、删除、登录渐变、统计卡）缺对应 token，导致 60+ 处硬编码。本变更严格按 spec.md L52-L54：先 A-P1-03 补 token，再 A-P0-03 批量替换。

## Goals / Non-Goals

**Goals:**
- 补全 5 类功能色 Token（like / danger-deep / login-gradient / stat-card / border），TypeScript const 类型 + CSS var :root 双导出
- 全项目 60+ hex/rgba 硬编码替换为 UnoCSS 原子类 / CSS var，硬编码残留 ≤ 5（仅 markdown 代码高亮专用色）
- pnpm build 成功 + pnpm type-check 0 error，无白底白字 / 未解析 class 等可读性 bug

**Non-Goals:**
- 不做暗黑模式（仅 CSS var 预留）
- 不改 Naive UI 主题结构
- 不重构 ArticleMarkdown 结构（A-P1-04 另处理）

## 设计：功能色 Token 扩展（A-P1-03）

### 1. designTokens 扩展段

对齐既有 `text-brand` / `bg-card` 风格，新增命名空间：

| Token（UnoCSS 原子类） | Hex 值 | 用途 | 对应 CSS var |
|---|---|---|---|
| `text-like` / `bg-like` | `#f59e0b` (amber-500) | 点赞按钮/图标/计数高亮 | `--color-like` |
| `text-danger-deep` / `bg-danger-deep` | `#ef4444` (red-500) | 删除按钮/危险操作强调（比 error 深） | `--color-danger-deep` |
| `text-login-gradient-start` / `bg-login-gradient-start` | `#6366f1` (indigo-500) | 登录页渐变起点（复用 brand 色） | `--color-login-gradient-start` |
| `text-login-gradient-end` / `bg-login-gradient-end` | `#7c3aed` (violet-600) | 登录页渐变终点（原硬编码 violet） | `--color-login-gradient-end` |
| `text-stat-card` / `bg-stat-card-bg` | `#f0fdfa` (teal-50) | 统计卡背景色（stats 卡片区分普通卡） | `--color-stat-card-bg` / `--color-stat-card-text` |
| `border-neutral`（已有）+ `border-neutral-light` | `#e4e4e7` / `#f4f4f5` | 边框色（已有 neutral.border + 细分 border-light 复用） | `--color-neutral-border` / `--color-neutral-border-light` |

> **注**：
> - `danger-deep` vs 既有 `error`：`error: #d03050`（Naive UI 原生错误色，表单校验用）；`danger-deep: #ef4444`（删除按钮/红色警示用，更深更醒目）
> - `login-gradient-start` 复用 brand.DEFAULT，保证品牌一致性；end 用 violet 形成 indigo→violet 渐变（原登录页视觉保留）

### 2. TypeScript 类型 + CSS var 双导出实现

```ts
// packages/uno-preset/src/index.ts 变更：
// (1) 扩展 designTokens.colors 段新增 like/danger-deep/login-gradient/stat-card
// (2) 新增 preflight 段，把 colors 映射为 --color-xxx CSS var 注入 :root
// (3) 同时提供 theme.colors 和 CSS var，scoped style 里用 var(--color-like) 也能引用
```

preflight 结构：
```ts
const preflight: Preset['preflights'] = [{
  layer: 'base',
  getCSS: (ctx) => {
    // 遍历 designTokens.colors 扁平生成 --color-xxx = hex
    // 同时把 neutral.border / neutral.border-light 映射到 --color-border / --color-border-light
  }
}]
```

保证双通道：
- 原子类通道：`text-like` → UnoCSS parse theme.colors.like
- CSS 变量通道：`color: var(--color-like)` → scoped style 可用

## 设计：60+ 硬编码批量替换（A-P0-03）

### 1. 色值分组映射表（等价替换，pixelmatch ≤3%）

| 原硬编码（hex/rgba/原子类等价） | 目标 Token（UnoCSS 或 CSS var） | 说明 |
|---|---|---|
| `#6366f1` / `text-indigo-500` / `bg-indigo-500` | `text-brand` / `bg-brand` | 品牌主色 |
| `#818cf8` / `text-indigo-400` | `text-brand-hover` | 品牌 hover |
| `#4f46e5` / `text-indigo-600` | `text-brand-pressed` | 品牌 pressed |
| `#eef2ff` / `bg-indigo-50` | `bg-brand-bg` | 品牌浅底 |
| `#18181b` / `text-gray-900` | `text-text1` | 一级文本 |
| `#3f3f46` / `text-gray-700` | `text-text2` | 二级文本 |
| `#71717a` / `text-gray-500` | `text-text3` | 三级文本 |
| `#a1a1aa` / `text-gray-400` | `text-text3`（近似） | 四级文本降级 text3 |
| `#e4e4e7` / `border-gray-200` | `border-neutral` | 边框 |
| `#f4f4f5` / `border-gray-100` | `border-neutral-light` | 分割线 |
| `#ffffff` + `shadow-sm` | `bg-card shadow-card` | 卡片 |
| `#fafafa` / `bg-gray-50` | `bg-page` | 页面底色 |
| `#f59e0b` / `text-amber-500` | `text-like` / `bg-like` | 点赞色 |
| `#ef4444` / `text-red-500` | `text-danger-deep` / `bg-danger-deep` | 删除深红字 |
| `#d03050` / Naive UI error | `text-error` | 既有 error（表单校验用） |
| `#7c3aed` / violet 系 | `bg-login-gradient-end` / `var(--color-login-gradient-end)` | 登录页渐变终点 |
| `#f0fdfa` / teal-50 | `bg-stat-card-bg` | 统计卡背景 |
| `rgba(24,24,27,.04)` 类 | `shadow-card` / `shadow-hover` / `shadow-pop` | 阴影（已定义） |
| 代码高亮 `#fde68a` 等 | **保留例外**（markdown 专用，属 A-P2-05） | 不替换 |

### 2. 替换执行策略

- **CommentPanel.vue / TocNav.vue / Login.vue / ArticleDetail.vue**：style scoped 里 hex → `var(--color-xxx)`，模板里 class 写死 → UnoCSS 原子类
- **ArticleMarkdown.vue**：scoped style 全硬编码 → CSS var，模板内 class 不重构（A-P1-04 另做）
- **其余 views/components**：`text-gray-*` → `text-text*`，`bg-gray-*` → `bg-page/bg-card`，`border-gray-*` → `border-neutral*`
- **删除废定义**：若某组件 style 块替换后为空，删除空块（如 A-P2-04 DashboardLayout 先例）

### 3. 质量门禁防回归

- 替换前后 5 核心页截图 pixelmatch ≤3%
- `pnpm typecheck` 无 type error（含 UnoCSS theme 类型）
- `pnpm build` 构建无 error（UnoCSS parse 到新 token）
- 人工走查：无白底白字 / class 未解析（text-brand 变 text-[object Object] 类 bug）

## Decisions

| 决策 | 选择 | 替代方案 | 理由 |
|---|---|---|---|
| Token 命名空间 | 扁平 `colors.like` / `colors['danger-deep']`（与 `colors.success` 同级） | 嵌套 `colors.functional.like` | 扁平命名与既有 success/warning/error 风格一致，原子类直接 `text-like` 最简洁 |
| danger-deep vs error 双轨 | 双轨保留（error 表单用 / danger-deep 删除用） | 合并 danger-deep 到 error | 删除按钮需要更深红（#ef4444 vs #d03050），视觉层级不同，强行合并会导致表单校验红和删除红混淆 |
| 登录渐变终点 violet | 保留并登记为 login-gradient-end token | 改为 brand 色消除 violet | 登录页渐变已是成熟视觉（indigo→violet 品牌氛围强），按 spec A-P0-03 §技术实现要求"先确认产品是否保留，保留则补 Token"，此处保留 |
| markdown 代码高亮色 | 例外不替换（≤5 处允许） | 一并替换 | 代码高亮色属语法专用（A-P2-05 后续设计 token 化），本次允许保留 |
| 双通道导出 | TS const + CSS var :root 双导出 | 仅 UnoCSS theme | scoped style 中 `background: linear-gradient(...)` 无法用 UnoCSS 原子类，必须有 CSS var |

## Risks / Trade-offs

- [UnoCSS parse 不到新 token] → 新增颜色先写最小化 smoke test：构建后用 unocss inspect 确认 text-like 有 CSS 输出
- [替换后色差 pixelmatch >3%] → 先替换 CommentPanel 单文件 + 截图对比，确认色值映射表无误再全量替换
- [scoped style 里 linear-gradient 用 hex] → 改为 `linear-gradient(var(--color-login-gradient-start), var(--color-login-gradient-end))`
- [替换 60+ 处易漏] → 用 git grep 生成基线清单，替换后再 grep 核对 hex 残留

## Migration Plan

1. **补 Token（A-P1-03）**：修改 uno-preset/index.ts，新增 colors 段 + preflight CSS var；pnpm typecheck 通过
2. **生成硬编码清单（A-P0-03 baseline）**：`git grep -nE '#[0-9a-fA-F]{6}|rgba\(' vue-web-ui/src --include=*.vue --include=*.ts` → 清单
3. **按映射表批量替换**：按优先级从高到低（CommentPanel → ArticleMarkdown → TocNav → Login → ArticleDetail → 其余）
4. **质量门禁**：pnpm install（缺 node_modules）→ pnpm build → pnpm type-check
5. **Git 双提交**：主代码 commit → issues-checklist 回写 commit
