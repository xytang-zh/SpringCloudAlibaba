## Purpose

定义前端页面在 Naive UI 组件化下的行为契约：交互元素一律使用 Naive UI 组件、布局区块优先使用 `n-card`、主内容区撑满父容器宽度，使全站视觉与实现方式一致、简洁、可维护。

## ADDED Requirements

### Requirement: 交互元素必须使用 Naive UI 组件

页面中承担交互或展示语义的元素（按钮、输入框、文本域、标签、列表、分页、单选、复选、开关、空态、加载态、骨架屏、标签页、下拉、气泡、弹窗、消息提示等）**MUST** 使用 Naive UI 对应组件实现，**MUST NOT** 用原生 HTML 标签（`<button>`/`<input>`/`<span>` 等）加 CSS 模拟其交互与外观。

- 例外：纯布局容器（`div`/`flex` 网格）与文本排版可保留原生标签，但具有"区块/卡片/面板"语义的容器见下条要求。

#### Scenario: 按钮使用 Naive UI 组件

- **WHEN** 页面渲染一个按钮（如"发布""登录""保存"）
- **THEN** 该按钮由 `n-button` 组件渲染，具有 Naive UI 的圆角、hover、disabled 等标准行为

#### Scenario: 分页与列表使用 Naive UI 组件

- **WHEN** 列表型页面渲染分页器与列表项
- **THEN** 分页器使用 `n-pagination`，列表项使用 `n-list`/`n-card` 承载，空态使用 `n-empty`

### Requirement: 布局区块使用 n-card

具有"区块/卡片/面板"语义的容器（页面主内容卡、分组卡、统计卡、表单卡、列表行卡等）**MUST** 使用 `n-card` 实现，**MUST NOT** 用裸 `div` 加手写边框、圆角、阴影模拟卡片外观。

- `n-card` 的 `bordered`、圆角、内边距、阴影须遵循全站统一规范（见卡片一致性要求）。

#### Scenario: 内容区块以 n-card 承载

- **WHEN** 页面渲染一个分组信息块（如作者信息、统计卡、表单区）
- **THEN** 该块由 `n-card` 组件承载，未使用手写 `border`/`rounded`/`box-shadow` 的裸 `div` 模拟

### Requirement: 主内容区撑满父容器

公开页与 dashboard 页的右侧主内容区 **MUST** 占满父容器可用宽度与剩余高度，**MUST NOT** 使用 `max-w-*` + `mx-auto` 居中造成左右留白（撰写文章页等宽幅布局例外）。

- 内容区内部页面组件直接填充整宽，卡片不再被外层居中约束。

#### Scenario: 内容区宽度占满

- **WHEN** 在宽屏（≥1280px）下访问公开首页或 dashboard 任一页面
- **THEN** 主内容区宽度等于右侧卡片容器全宽，未出现左右大块留白

### Requirement: 卡片视觉属性全站统一

所有 `n-card` 的视觉属性（`bordered`、圆角、内边距、阴影、标题样式）**MUST** 符合全站统一规范：同层级卡片使用相同 `bordered` 与内边距，嵌套卡片不产生双重边框或冗余内边距。

#### Scenario: 嵌套卡片无双重边框

- **WHEN** 布局外层卡片内再放入一张页面卡片
- **THEN** 相邻的两层卡片边框/背景区分清晰，未出现"边框贴边框"或重复内边距导致的视觉臃肿

### Requirement: 功能图标统一出口

页面内功能图标 **MUST** 从 xicons 生态（`@vicons/*`，当前为 `@vicons/ionicons5`）引入，且经 `components/icons.ts` 统一出口引用，**MUST NOT** 在页面内散落 `import { xxx } from '@vicons/ionicons5'`，**MUST NOT** 用 `<i>`/内嵌 SVG/emoji 充当功能图标。

- 菜单图标仍经 `components/icon-map.ts` 按后端菜单 key 映射。

#### Scenario: 图标经统一出口引用

- **WHEN** 页面需要展示一个功能图标（如搜索、通知、点赞）
- **THEN** 该图标从 `components/icons.ts` 导出，未在页面内直接 import 图标库