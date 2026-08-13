## Why

当前前端（Vue 3 + Naive UI + UnoCSS）已具备较高的 token 化程度（uno-preset 设计 token + `@sca/ui` themeOverrides 双通道），但**全部样式均为浅色单主题**：`n-config-provider` 未绑定 `:theme`，uno-preset 的 `:root` CSS 变量一次性写死，`markdown.scss` 中已留有 `[data-theme='dark']` 预留注释但从未实现——深色阅读场景缺失。同时存在少量违背「禁止裸值」规范的残留：硬编码 hex（`ArticleDetail.vue` `#fff`、`CommentPanel.vue` `#fef2f2`）、非 token 色类（`Home.vue` `text-gray-400`）、登录页裸字号与重复阴影值，以及可访问性细节缺陷（无全局 focus-visible、头像下拉仅 hover 触发）。这些细节不一致直接违背 CLAUDE.md 的样式规范与 `frontend-visual-design` 规格，需统一治理。

## What Changes

- **明暗双主题系统**：新增 `data-theme="light|dark"` 数据主题机制，uno-preset preflight 注入双档 CSS 变量，`@sca/ui` 导出明暗两套 Naive UI themeOverrides，`App.vue` 动态绑定 `n-config-provider :theme` 联动组件级深色化
- **主题切换入口**：NavBar 增加主题开关按钮（明/暗图标切换），localStorage 持久化用户选择，首次访问跟随系统 `prefers-color-scheme` 作为初始值（仅决定初始值，样式表现全走 `data-theme`，不引入 media query 样式）
- **样式细节治理**：清理全部硬编码 hex / 裸字号 / 重复阴影 / 非 token 色类，统一引用 token 与语义类；修复可访问性细节（focus-visible 可见性、下拉菜单 hover+click 双触发）
- **暗色适配收尾**：登录页渐变、搜索高亮、统计卡底色、markdown 代码块等特写色补暗色档
- 全程**不涉及后端接口变更**

## Capabilities

### New Capabilities

- `theme-system`: 明暗双主题能力——数据主题切换机制、双档设计 token、Naive UI 主题联动、持久化与初始值策略

### Modified Capabilities

- `frontend-visual-design`: 设计 token 体系扩展为「明暗双档」承诺（暗色档 token 全覆盖、组件级深色联动），并新增「主题切换入口」与「可访问性细节」需求

## Impact

- **模块**：
  - `vue-web-ui/packages/uno-preset/src/index.ts` — designTokens 增加 dark 档、preflight 双档注入
  - `vue-web-ui/packages/ui/src/index.ts` — 拆分明/暗两套 `themeOverrides`（含 Naive `darkTheme` 底色的 common 覆盖）
  - `vue-web-ui/src/App.vue` — `n-config-provider` 绑定动态 theme/theme-overrides；`src/components/NavBar.vue` 新增主题开关
  - 新增 `vue-web-ui/src/hooks/useTheme.ts`（或 `src/utils/theme.ts`）+ 必要防护（避免首屏闪烁的首字节注入样式）
  - 全站 scoped 样式引用 `--color-*` 变量的位置补暗色档；`src/assets/markdown.scss`、`global.css` 启用预留暗色块
- **接口**：无后端接口变更；不新增依赖（使用现有 `@vueuse/core` 或原生实现）
- **风险**：主题切换涉及全站所有颜色通道，需以「双档 token 值一致性」回归验证首页/登录/详情/个人主页四大页面的明暗两态