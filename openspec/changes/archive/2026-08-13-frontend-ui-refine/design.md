## Context

当前前端样式有两条通道，均为单一浅色档：
1. **UnoCSS 通道**（`packages/uno-preset`）：`designTokens` 定义色板/圆角/阴影/字号/断点/层级，preflight 在 `:root` 一次性注入约 30 个 `--color-*` CSS 变量，供原子类与 scoped style 引用；无 `dark:` 变体配置。
2. **Naive UI 通道**（`packages/ui`）：`themeOverrides`（primaryColor、Menu 选中态等）在 `App.vue` 的 `n-config-provider` 静态绑定；未绑定 `:theme`，无 darkTheme。

已落位的既有事实：`markdown.scss` 注释已预留 `[data-theme='dark']` 代码块覆盖块（D4 决策，未实施）；CLAUDE.md 强制「暗黑模式用 `dark:` 前缀，禁止 prefers-color-scheme」；`@vueuse/core` 已在依赖中（可复用 `useDark`/`useColorMode` 或原生实现）；实际安装 Naive UI 2.44.1。

## Goals / Non-Goals

**Goals:**
- 一套数据主题（`data-theme`）同时驱动 CSS 变量档位与 Naive UI 组件主题档位，切换零依赖后端、不刷新
- 双档值收敛在两处声明点（uno-preset tokens 与 `@sca/ui` overrides），页面代码不感知主题切换
- 顺带完成既有视觉残留清理（裸 hex/裸字号/非 token 灰阶/重复阴影）
- 首屏不闪白（首字节前注入初始主题）

**Non-Goals:**
- 不做三级主题（如跟随系统实时切换），仅 light/dark 两档 + 首次跟随系统
- 不做主题可视化配置面板（仅顶栏开关）
- 不引入新增依赖（若原生实现足够，则不引 `@vueuse/core` 的 useDark）
- 不动后端接口与数据契约

## Decisions

### D1：`data-theme` 数据主题 + CSS 变量双档（而非 media query `prefers-color-scheme`）

UnoCSS preflight 输出两份变量档位：`:root { --color-page: #fafafa; ... }`（浅色）与 `[data-theme='dark'] { --color-page: #101014; ... }`（深色），深色档用 `[data-theme='dark']` 提升优先级覆盖同名变量；同时为 UnoCSS 的 `dark:` 变体配置 `variant` 的 selector 指向 `[data-theme='dark']`，使 CLAUDE.md 要求的 `dark:` 前缀原子类可用。

**理由**：CLAUDE.md 红线「暗黑模式用 dark: 前缀，禁止 prefers-color-scheme」禁止的是媒体查询驱动样式；数据主题让用户选择唯一可持久化，且 `data-theme` 天然服务于 markdown.scss 已预留的 D4 覆盖块。
**备选**：纯 `darkTheme`（Naive 组件包）——无法覆盖 UnoCSS 层页面底色/字体色；纯 CSS 变量——组件内部样式变不了；故必须双通道联动，D1 是唯一满足 spec「双档 token + 组件深色联动」的路径。

### D2：主题状态单源：`ref` + `html[data-theme]` 同步，轻量 hook（不引入 store）

新增 `src/hooks/useTheme.ts`：主题态为模块级 `ref<'light' | 'dark'>`（跨组件共享，无须 Pinia），初始化依次走「localStorage 显式值 → 系统偏好初始值 → 默认 light」；切换时同步写 `document.documentElement.dataset.theme`、`localStorage`（key 如 `sca-theme`，经 `@sca/utils` 的 storage 封装读取，遵守红线 5）。首屏防闪：`index.html` 内联一段首字节 `<script>` 在 CSS/JS 加载前按同一策略设好 `data-theme`（与 hook 共享同一 key 与解析逻辑，避免 FOUC）。

**理由**：改为 Pinia store 会引入全局副作用依赖，超出切换需求；模块级 ref 已满足「NavBar 开关 ↔ App.vue 绑定」两点通信。防闪脚本必须首字节，否则深色用户首屏闪白，违背 spec「首屏不闪白」场景。
**备选**：`@vueuse/core` 的 `useDark`——可减少约 60 行，但它默认以 class 挂载、需要额外定制 selector 且首屏防闪仍需手写内联脚本；原生实现逻辑直白、无依赖，选原生。

### D3：`@sca/ui` 导出 `lightThemeOverrides` / `darkThemeOverrides` 双套

dark 套在浅色套基础上覆盖：`common` 增加 Naive 深色底（用 `darkTheme` 的 baseColor `#101014`、`bodyColor` 等，边框/文字统一为 uno-preset 暗色档同值）；`Menu.itemColorActive` 提供暗色允许的选中底（深靛蓝底+亮文字，如 `#312e81 → #e0e7ff` 系）；保留全部浅色档位不变导出兼容旧引用，`themeOverrides` 名保留指向浅色套（或删除旧名并全量迁移内联——见 tasks 选择）。`App.vue` 用 computed 选套：`:theme="isDark ? darkTheme : null"` + `:theme-overrides="isDark ? darkOverrides : lightOverrides"`（`darkTheme` 从 `naive-ui` 引入，作为 dark overrides 的姿态基底，值不一致处以 our dark overrides 为最终覆盖）。

**理由**：组件内部实现（如输入框 hover 边框、下拉底色）不读 CSS 变量，必须由组件主题通道覆盖；dark overrides 与 CSS 变量同值，避免「组件比页面浅/深半档」的观感断裂。
**备选**：仅用 `darkTheme` 不覆盖——官方深色底色与我们的 token 浅色档同套生成，卡片/文字会在部分组件上产生不可控混色，否。

### D4：校对规则：三态上下文 + 灰度等级对照表

整理一份「明/暗两态值对照表」作为实施基准：每档列 `page/card/text1/2/3/border/brand(+hover/pressed/bg)` 与特写色（`stat-card-bg`、`search-highlight-*`、`login-gradient-*`、`code-*` 等）共 20 余项。暗色档用「页面 #101014、卡片 #18181c、边框 #2a2b30、三级文字 #e4e4e7/#a1a1aa/#71717a」等映射；登录渐变深色档加深为 `#4f46e5 → #6d28d9`；搜索高亮深色档用深琥珀底亮琥珀字（`#78350f → #fde68a` 反转）。对比度验收以 spec 场景为准（正文 ≥4.5:1）。

**理由**：暗色不是「把颜色取反」，需要按语义挑选在深底上成立的色值；对照表保证实施时双通道值不漂移。
**备选**：逐页目测调色——不可回归、不可验证，否。

### D5：下拉双触发 + focus-visible 全局样式

`NavBar` 头像下拉由 `trigger="hover"` 改为 `trigger="click"`（或 hover+click，Naive 支持 `trigger` 数组），并补 `document click 外收起` 行为（Naive 默认支持）；`global.css`（或 preflight）补全局 `:focus-visible` 焦点环（与品牌色一致的 2px ring），light/dark 两态同值可见。

**理由**：spec「下拉菜单可点击触发」「键盘焦点可见」两场景；原 hover-only 在触摸设备不可用。
**备选**：悬停仅展开不点击可用——与 spec 冲突，否。

### D6：残留清理范围与方法

按「零残留」spec 清理：`Home.vue` `text-gray-400` → `text-text3`；`Login.vue` 裸阴影 → `shadow-pop` token、`font-size: 28px/13px` → `text-h1`/`text-body` 语义类（28px 与 `text-h1` 32px 有差异，如视觉偏差 >2px 则保留 28px 但改用 token 变量 `--font-size-h1` 档或新增 `text-h2`——见 tasks 校验）；`ArticleDetail.vue` `#fff`→ `--color-card`、裸字号 `0.95rem/0.75rem` → 语义类；`CommentPanel.vue` `#fef2f2` → 新增语义变量（如 `--color-danger-bg`，与 Naive 错误浅底同值，暗色档给深红底）；`markdown.scss` 启用预留 `[data-theme='dark']` 覆盖块（若值不变则删除预留注释并确认变量已覆盖）。清理以「视觉等价」为验收（除特意修正的对比度问题外，浅色态观感不变）。

**理由**：spec「视觉残留零清理」要求；全部为纯迁移，低风险。
**备选**：只做主题不清理残留——残留会在暗色档放大观感断裂，否。

## Risks / Trade-offs

- **[全站回归面大]** 主题切换触及所有颜色通道与多数页面 → 以「明暗对照：首页/文章详情/登录/个人主页 4 页 × 2 态」为核心验收清单，配合 `pnpm typecheck` 与 `pnpm build` 把关；色彩残点检索（全局 `[0-9a-f]{3,6}` hex、`gray-400` 等）作为零残留验证手段
- **[暗色对比度失焦]** 深色调值手误导致部分次要文字低于 3:1 → 以 D4 对照表为唯一取值源，验收时重点抽查 text3/border 档
- **[首屏防闪脚本与 hook 逻辑漂移]** `index.html` 内联脚本与 `useTheme` 各自实现解析，可能未来改 key 不同步 → 将 key 常量与解析策略注释互指（单点注释说明），tasks 中把「改 key 需同改两处」列为验收项
- **[Naive darkTheme 与外部覆盖冲突]** 组件内部主题优先级：`theme-overrides` 高于 `theme`，两态切换时 overrides 不完整会导致局部浅底残留 → dark overrides 按「覆盖全部浅色档声明过的 key」原则补齐，验收逐组件走查表单/菜单/表格

## Migration Plan

纯前端变更，无数据迁移。实施顺序：uno-preset 双档 → `@sca/ui` 双套 → `useTheme` + 防闪脚本 → `App.vue` 绑定 → NavBar 开关 → 页面残留清理与特写色暗色档 → 明暗对照验收。回滚：以 git 提交为单位整体回退即可（无 DB/接口牵连）。

## Open Questions

无（关键决策已在 D1-D6 落定）。