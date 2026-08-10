## Context

- `PublicLayout`：根 `min-h-screen flex flex-col bg-gray-50`，NavBar（全宽白底 `h-14 bg-white border-b`）+ `main flex-1`（Home 自带 `max-w-5xl mx-auto px-4 py-6`）+ footer。
- `DashboardLayout`（上变更已改）：根 `h-screen flex flex-col bg-gray-50`，NavBar + `flex gap`（aside 白底 border-r + main `p-6` 内 n-card 右侧内容卡片）。
- `NavBar` 为两布局共用组件，内部 `max-w-[1440px] mx-auto` 三列网格。
- 上一变更中 dashboard 右侧内容已卡片化（`n-card`，`meta.noCard` 例外），本变更补齐顶栏与左侧菜单并统一 10px 间距；公开页整页卡片化。

## Goals / Non-Goals

**Goals:**
- 公开页顶栏与内容区各为一个卡片，间距 10px。
- 个人主页顶栏、左菜单、右内容均为卡片，间距 10px。
- 两布局根容器 padding 统一为 10px。

**Non-Goals:**
- 不改页面内部内容结构与组件样式。
- 不改登录页/注册页（独立渐变卡片）。
- 不改 footer 呈现。
- 不动后端。

## Decisions

### D1 NavBar 组件本身卡片化（两布局共用）

`NavBar` 根 `header` 从「全宽白底 border-b」改为卡片样式：`bg-white rounded-lg border border-gray-200 shadow-sm`，内部 `max-w-[1440px] mx-auto` 结构保留。两布局共用组件，一处改动全局生效。

- **sticky 处理**：卡片化后 sticky 贴顶会与布局 10px padding 冲突，调整为 `sticky top-2.5`（10px），滚动时卡片悬浮在距视口顶 10px 处。
- **替代方案**：每个布局各自包卡片。否决——重复且易漂移。

### D2 PublicLayout：根 padding 10px + 内容整体卡片

```
PublicLayout（bg-gray-50 p-2.5 flex flex-col gap-2.5）
├─ NavBar（卡片，shrink-0）
├─ main（flex-1 min-w-0，纵向撑满）
│   └─ n-card（max-w-6xl w-full mx-auto flex-1 min-h-0，承载 router-view）
└─ footer（文本居中，不卡片化）
```

- 内容卡片用 `n-card`（与 dashboard 右侧一致），`flex-1` 填满内容区。
- Home 等页面内部 `max-w-5xl` 保留，卡片内自然偏窄居中，不做额外改动。

### D3 DashboardLayout：三卡片 + 10px 间距

```
DashboardLayout（h-screen flex flex-col bg-gray-50 p-2.5 gap-2.5 overflow-hidden）
├─ NavBar（卡片，shrink-0，sticky top-2.5）
└─ div（flex flex-1 min-h-0 gap-2.5）
    ├─ aside（卡片：w-52 bg-white rounded-lg border shadow-sm flex flex-col min-h-0）
    └─ main（flex-1 min-w-0 flex flex-col overflow-y-auto，面包屑 + 内容卡片）
        └─ n-card（max-w-6xl mx-auto flex-1，router-view；noCard 例外宽幅）
```

- aside 由「白底 border-r」改为卡片样式（加圆角/边框/阴影），宽度保持 w-52。
- main 移除 `p-6`，间距改由根 `gap-2.5` 提供，内部面包屑与原 n-card 结构不变。

### D4 间距实现：padding + gap 双 2.5（10px）

10px = UnoCSS `2.5`：根容器 `p-2.5`，卡片间用 `gap-2.5`。两布局统一，避免魔法间距。

## Risks / Trade-offs

- [sticky 顶栏与 10px padding 冲突] → NavBar `sticky top-2.5`，滚动时卡片悬浮于视口顶 10px；若 sticky 表现不佳可降级移除 sticky。
- [公开页内容卡片与 Home 内部 max-w 嵌套导致内容偏窄] → 内容卡片 `max-w-6xl`，Home 的 `max-w-5xl` 保留，视觉可接受；后续可统一收敛。
- [卡片化后 aside 圆角与滚动条] → aside 卡片圆角不影响内部滚动，`overflow-hidden` 于卡片外、内部滚动区独立。

## Migration Plan

- 纯前端样式改动，无数据迁移；dev server 热更新即时生效，回滚仅需还原三个组件文件。