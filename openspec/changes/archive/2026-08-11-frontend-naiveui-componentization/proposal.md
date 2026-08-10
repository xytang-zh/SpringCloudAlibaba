## Why

当前前端页面虽已卡片化（CSDN 风格：顶栏 + 左侧菜单 + 内容区），但大量页面仍用「原生 HTML 标签（`div`/`span`/`button`/`input`）+ UnoCSS 原子类」手写交互元素与区块边框，未充分利用 Naive UI 组件库。设计稿（MasterGo 线框图，见 `img.png`）为单色浅灰布局：顶栏 + 左侧窄菜单栏 + 主内容区白色卡片，内容区应占满父容器宽度。需系统性将交互元素组件化、布局区块收敛到 `n-card`、内容区撑满，提升全站一致性、可维护性与视觉简洁度。

## What Changes

- **交互元素组件化**：按钮、输入框、标签、列表、分页、单选/复选、空态、加载、骨架屏等交互元素一律改用 Naive UI 组件，替换「原生标签 + CSS 模拟」写法
- **布局容器优先 `n-card`**：承担"区块/卡片/面板"语义的 `div`/`flex` 改为 `n-card`（含 bordered/圆角/内边距统一），减少裸 `div` + 手写阴影边框
- **内容区撑满父容器**：去除公开页与 dashboard 内容区的 `max-w-6xl mx-auto` 居中限制，内容占满右侧卡片宽度（撰写页保持宽幅）
- **全站 `n-card` 规范统一**：逐页走查，统一 `n-card` 的 `bordered`/圆角/内边距/阴影，消除嵌套冗余与双重边框
- **图标规范保持**：继续走 xicons（`@vicons/ionicons5`），经 `components/icons.ts` 统一出口

## Capabilities

### New Capabilities

- `frontend-componentization`: 前端 Naive UI 组件化与布局撑满要求——交互元素组件化、`n-card` 布局规范、内容区宽度策略

### Modified Capabilities

无。本次为纯前端组件/样式层面调整，不改变任何既有行为要求（路由结构、接口契约、权限逻辑均保持稳定）。

## Impact

- `vue-web-ui/src/layouts/`：`PublicLayout.vue` / `DashboardLayout.vue`（内容区撑满、卡片层级调整）
- `vue-web-ui/src/views/**`：全部页面（交互元素组件化 + `n-card` 规范化 + 去居中撑满）
- `vue-web-ui/src/components/`：`ArticleCard.vue` 等通用卡片组件视觉统一
- `vue-web-ui/src/assets/` 或全局样式：清理随组件化移除的手写样式
- 不改后端接口、不改路由 path/name、不改依赖

## Non-goals

- 不改后端接口、数据结构与权限逻辑
- 不改路由 path / name，仅可能补充视觉相关 meta 字段
- 不引入新 UI 库（仅用 Naive UI）与新的图标集
- 不做深色模式、不做跨端应用拆分
- 不重排页面信息架构（仅改承载方式与布局宽度，不改内容组织）