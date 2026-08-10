## 1. NavBar 卡片化（两布局共用）

- [x] 1.1 `src/components/NavBar.vue`：`header` 由「全宽白底 border-b」改为卡片样式 `bg-white rounded-lg border border-gray-200 shadow-sm`，`sticky top-2.5`
- [x] 1.2 内部 `max-w-[1440px] mx-auto` 三列栅格与 hover/搜索样式保持不变
- [ ] 验收：`pnpm dev` 两布局（公开页/个人主页）顶栏均呈卡片样式（需人工 UI 验证）

## 2. PublicLayout 公开页卡片化

- [x] 2.1 `src/layouts/PublicLayout.vue`：根容器改为 `bg-gray-50 p-2.5 flex flex-col gap-2.5`
- [x] 2.2 `main` 内用 `n-card`（`max-w-6xl w-full mx-auto flex-1`）统一包裹 `router-view`
- [ ] 验收：`pnpm dev` 首页顶栏与内容为两个卡片、间距 10px（需人工 UI 验证）

## 3. DashboardLayout 三区域卡片化

- [x] 3.1 `src/layouts/DashboardLayout.vue`：根容器改为 `h-screen flex flex-col bg-gray-50 p-2.5 gap-2.5 overflow-hidden`
- [x] 3.2 `aside` 由「白底 border-r」改为卡片样式（`bg-white rounded-lg border border-gray-200 shadow-sm`），宽度保持 `w-52`
- [x] 3.3 `main` 移除 `p-6`，保留面包屑与 `n-card` 右侧内容卡片结构（`max-w-6xl mx-auto flex-1`），间距由根 `gap-2.5` 提供
- [ ] 验收：`pnpm dev` 登录后顶栏/左菜单/右内容三区域均为卡片、间距 10px（需登录后人工 UI 验证）

## 4. 整体验证

- [x] 4.1 `pnpm typecheck` 通过
- [ ] 4.2 浏览器验证两布局卡片化与 10px 间距（公开页无需登录、个人主页需登录，均需人工 UI 验证）