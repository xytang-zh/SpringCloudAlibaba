## 1. 双档 token 基座（uno-preset + @sca/ui）

- [x] 1.1 在 `design.md` D4 基础上整理「明/暗两态值对照表」（page/card/text1-3/border/brand 系/功能色/特写色共 20+ 项），写入 uno-preset 注释作为实施基准
- [x] 1.2 `packages/uno-preset`：designTokens 增加 `dark` 档数据结构，`buildColorVarsCSS()` 输出 `[data-theme='dark']` 变量覆盖块（含 page/card/text1-3/border/brand-hover-pressed-bg/特写色全量）
- [x] 1.3 `packages/uno-preset`：为 UnoCSS 变体配置 `dark:` 前缀 selector 指向 `[data-theme='dark']`（满足 CLAUDE.md「dark: 前缀」规范，供后续/现存暗色原子类使用）
- [x] 1.4 `packages/ui`：`themeOverrides` 拆分为 `lightThemeOverrides` / `darkThemeOverrides` 双套（dark 套覆盖 common 底色 `#101014`、Menu 选中态暗色档等全部浅色档声明过的 key），保留主题色导出一致性
- [x] 1.5 验证：切换 `data-theme` 后原子类（bg-page/bg-card/text-text1/border-neutral）与组件的 CSS 变量解析到暗色档

## 2. 主题切换机制（useTheme + App 绑定 + 防闪）

- [x] 2.1 新增 `src/hooks/useTheme.ts`：模块级 `theme` ref，初始化「localStorage 显式值 → 系统偏好 → light」，切换时同步 `document.documentElement.dataset.theme` 与 localStorage（key 经 `@sca/utils` storage 封装，不裸写 localStorage）
- [x] 2.2 `index.html` 加首字节内联脚本：按 2.1 同一 key 与解析策略预置 `data-theme`，避免深色用户首屏闪白（注释互指 useTheme，防两处 key 漂移）
- [x] 2.3 `App.vue`：接入 useTheme，`n-config-provider` 动态绑定 `:theme="darkTheme"` 与 `:theme-overrides` 双套切换
- [x] 2.4 `src/components/NavBar.vue`：新增主题开关按钮（Moon/Sunny 语义图标随主题翻转 + hover 文案），接入 useTheme 切换
- [x] 2.5 验证：DevTools 无闪烁切换、刷新保持、首次深色系统无白闪、不加后端请求

## 3. 视觉残留清理（零残留 spec）

- [x] 3.1 `Home.vue`：`text-gray-400` → `text-text3`（列表底部加载态/无更多提示）
- [x] 3.2 `Login.vue`：裸阴影 `0 4px 16px rgba(...)` → `shadow-pop`/`--shadow-pop` token；标题 `font-size:28px` 与副标题 `13px` → 语义类或字号 token（如与 text-h1 有偏差，则按 D6 决策取值并注明）
- [x] 3.3 `ArticleDetail.vue`：`#fff` → `--color-card`；`0.95rem/0.75rem` 裸字号 → 语义字号类（清理注释「待 A-P1-04 统一」）
- [x] 3.4 `CommentPanel.vue`：`#fef2f2` → 新增语义 token（如 `--color-danger-bg`，uno-preset 注册 + 暗色档给深红底）
- [x] 3.5 全站检索确认无其他裸 hex / 非 token 灰阶类 / 重复裸阴影残留（grep `#[0-9a-f]{3,6}`、`gray-400|gray-\d+`）

## 4. 暗色档适配与预热（特写色 + 可访问性）

- [x] 4.1 `src/assets/markdown.scss`：启用既有 D4 预留 `[data-theme='dark']` 覆盖块（确认 code-* 变量暗色档已由 uno-preset dark 块覆盖，消除预留注释）
- [x] 4.2 `src/assets/global.css`：补全局 `:focus-visible` 焦点环（品牌色 2px ring，明暗两态可见）；搜索高亮变量若暗色档缺省则补值
- [x] 4.3 `NavBar` 头像下拉：`trigger="hover"` → `trigger="click"`（Naive 支持数组则 hover+click 双触发），点击外部收起
- [x] 4.4 登录页渐变/统计卡底色（stat-card-bg）/搜索高亮在暗色档的取值并按对照表落地（渐变加深、高亮字底反转等）

## 5. 验收与回归

- [x] 5.1 明暗对照走查：首页 / 文章详情 / 登录 / 个人主页（含菜单、表单、表格、下拉）四页 × 两态逐项核对（背景/卡片/文字三级/边框/选中态/特写色）
- [x] 5.2 对比度抽验：深色下正文 ≥4.5:1、次要文字 ≥3:1（text3/border 档重点抽查）
- [x] 5.3 `pnpm typecheck` + `pnpm build` 通过；无新增依赖
- [x] 5.4 回归：浅色态观感与改造前一致（视觉等价，对比度修正项除外）