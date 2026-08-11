## Why

当前前端页面已落地 CSDN 风格布局（顶栏 + 两栏），但视觉呈现以朴素灰白 + Naive UI 默认样式为主，缺乏统一的设计系统：色彩、圆角、阴影、间距未体系化，图标仅少量菜单使用 ionicons5（xicons 生态之一），页面观感平淡、层次与品牌感不足。需要一次系统性视觉美化，沉淀可复用的设计 token 与组件视觉规范，并产出可直接指导编码的页面设计文档（含设计图与路由清单）。

## What Changes

- 建立前端视觉设计系统：统一色板、字体、间距、圆角、阴影、层级，体系化定制 Naive UI `themeOverrides`
- 统一图标规范：全站图标统一走 xicons 图标库（`@vicons/*`），经 `icon-map.ts` 集中管理，禁止组件内散落导入
- 各页面视觉美化：公开前台（首页/关注/收藏/历史/搜索/文章详情/作者主页/消息）、登录注册页、dashboard 个人中心与后台管理各页统一视觉风格
- 产出详细页面设计文档 `design.md`：每页布局示意图、组件清单、交互细节、设计 token 对照
- 完整路由清单：列出全部页面路由的 path / name / meta / 布局归属，供设计文档与实现对照

## Capabilities

### New Capabilities

- `frontend-visual-design`: 前端视觉设计系统与页面美化要求——设计 token、Naive UI 主题定制、xicons 图标规范、通用组件视觉基线、各页面视觉设计要求

### Modified Capabilities

无。本次为纯前端视觉/样式层面调整，不改变任何既有行为要求（路由结构、接口契约、权限逻辑均保持稳定）。

## Impact

- `vue-web-ui/src/`：`main.ts` / `App.vue`（全局样式与主题装配）、`layouts/*`（布局美化）、`components/*`（通用组件视觉）、`views/*`（各页面美化）、`router/index.ts`（路由 meta 若需补充仅视觉相关字段）
- `vue-web-ui/packages/ui/`：`themeOverrides` 深化为完整设计 token
- `vue-web-ui/packages/uno-preset/`：UnoCSS 设计 token 预设（颜色/圆角/阴影变量）
- `vue-web-ui/package.json`：可能新增 xicons 子包（如 `@vicons/ionicons5` 已装，其余按需）

## Non-goals

- 不改后端接口、数据结构与权限逻辑
- 不改路由结构：页面路径 / name 保持稳定，仅可能补充视觉相关 meta 字段
- 不引入新 UI 库（仅用 Naive UI），不引入新的状态管理方案
- 不做跨端应用拆分，不处理深色模式（本次不做，后续单独变更）

## Affected modules

- `vue-web-ui/src/**`（页面/布局/组件/路由/全局样式）
- `vue-web-ui/packages/ui/`（主题 token）
- `vue-web-ui/packages/uno-preset/`（设计 token 预设）
- `vue-web-ui/package.json`（图标依赖按需补充）