## Why

上一变更已将个人主页右侧内容区卡片化，但全站其余区域（公开页顶栏与内容区、个人主页顶栏与左侧菜单）仍为无边框的纯色块，卡片风格未统一；各区域间距不恒定（dashboard 为 24px、公开页无显式间距）。本变更将全站布局统一为「卡片 + 10px 间距」风格，提升视觉层次与一致性。

## What Changes

- **公开页（PublicLayout）**：顶栏与内容区各为一个卡片，卡片间间距 10px；内容区以整体卡片承载 `router-view`（首页文章卡片流位于卡片内部）。
- **个人主页（DashboardLayout）**：顶栏、左侧菜单栏、右侧内容区均为卡片，三者间距 10px（右侧内容卡片为上变更已实现，本变更补齐顶栏与左侧菜单并统一 10px 间距）。
- **间距统一**：两个布局根容器 padding 调整为 10px，卡片之间自然形成 10px 间距。

## Capabilities

### New Capabilities

（无新增能力域，全部为既有能力的变化）

### Modified Capabilities

- `public-browse`: 公开页布局由「纯白块」改为「顶栏卡片 + 内容整体卡片 + 10px 间距」。
- `home-layout-breadcrumb`: 个人主页顶栏与左侧菜单栏卡片化，与右侧内容卡片统一，三者间距 10px。

## Impact

- **前端**
  - `vue-web-ui/src/layouts/PublicLayout.vue` — 顶栏/内容卡片化 + 10px padding
  - `vue-web-ui/src/layouts/DashboardLayout.vue` — 顶栏/左菜单卡片化 + 10px padding
  - `vue-web-ui/src/components/NavBar.vue` — 顶栏组件卡片化（两布局共用，全局生效）
- **后端**：无改动。

## Non-goals

- 不改变页面内部内容结构与组件样式（文章卡片、表格、表单等）。
- 不调整登录页/注册页布局（独立渐变背景卡片）。
- 不改变页脚（保持文本居中）。
- 不改动任何后端接口与数据。