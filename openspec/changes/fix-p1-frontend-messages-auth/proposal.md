# Proposal: Fix P1 Frontend Messages Route Auth (B-P1-06)

## 1. Why（问题/机会陈述）

**问题 B-P1-06：/messages 路由缺少登录态拦截（meta.requiresAuth 缺失）**

| 字段 | 内容 |
|------|------|
| **根因（一句话）** | `router/index.ts:L46-51` 定义 `/messages` 路由时仅写了 `meta: { title: '消息通知' }`，未对齐其他受保护路由（`/home/*`、`profileFallbackRoute`）统一加上 `requiresAuth: true` |
| **当前表现** | 未登录用户直接浏览器输 URL 访问 `/messages` → 直接进入 Messages.vue 页面，因消息 API 需鉴权，页面展示空白/加载失败，用户无法感知需要登录 |
| **预期表现** | 未登录访问 `/messages` → 立即重定向到 `/login?redirect=%2Fmessages`，登录成功后自动回跳消息中心 |
| **影响面** | 所有游客误访问消息页；直接链接分享给未登录用户时体验差 |

## 2. What Changes（变更范围）

### 2.1 路由 meta 补齐
1. `router/index.ts:L46-51` `/messages` 路由 meta 由 `{ title: '消息通知' }` → `{ requiresAuth: true, title: '消息中心' }`
   - 与 `buildDashboardChildren` L127-131、`profileFallbackRoute` L152-156 格式完全一致
   - title 统一改为「消息中心」（与消息模块语义对齐，避免"通知"歧义）

### 2.2 beforeEach 双保险兜底（兼容未来子路由）
1. `router/index.ts:L228-231` 原拦截逻辑保留（meta.requiresAuth 生效）
2. **新增 startsWith 兜底判断**：同步加一条 `if (to.path.startsWith('/messages') && !getToken())` 也走同一跳登录逻辑
   - 作用：未来新增 `/messages/mentions`、`/messages/system` 等子路由时即便漏写 meta.requiresAuth，也能被路径前缀拦截（双保险）
   - 与 `/home/*` L238 `originalPath.startsWith('/home')` 模式保持一致

### 2.3 注释同步校正
1. `router/index.ts:L8` 注释「独立布局页：保留顶栏：详情/作者主页/消息」→ 修正为「详情/作者主页」（消息已非公开可达）
2. `router/index.ts:L223` 注释「公开页（首页/搜索/详情/作者主页/消息）无 requiresAuth」→ 删除「/消息」

## 3. Capabilities（新/增强能力）
- 未登录访问 `/messages` → 100% 命中登录页（302 跳转无白屏），URL 自动携带 `?redirect=%2Fmessages`
- 登录页提交成功后读取 redirect query，一键回跳消息中心（与现有登录回跳逻辑复用，无需额外代码）
- 未来子路由 `/messages/xxx` 自动继承父级拦截（startsWith 兜底），不会再出现类似漏写 meta 的回归

## 4. Impact（影响面）
| 模块 | 影响程度 | 兼容性 | 说明 |
|------|----------|--------|------|
| router/index.ts（/messages 行） | 小 | 无破坏性 | 仅加 meta.requiresAuth；已登录用户行为完全不变 |
| router/index.ts（beforeEach 守卫） | 小 | 无破坏性 | 新增 startsWith 判断；命中条件与 meta 一致，不产生额外跳转 |
| Messages.vue | 无 | 100% 兼容 | 消息页组件本身零修改；未登录用户现在无法到达该组件（已在守卫层拦住） |

## 5. Non-Goals（明确不做）
1. ❌ 不在本 Change 中新增 `/messages/mentions`、`/messages/system` 子路由（仅为未来预留兜底能力）
2. ❌ 不修改 Messages.vue 内部消息拉取逻辑（守卫层拦住后，该页不会在未登录时渲染，API 不会被调用）
3. ❌ 不新增登录页消息专属引导文案（复用通用登录页即可）
4. ❌ 不修改消息 API 后端鉴权（网关层已有鉴权，本 Change 仅补前端守卫前置拦截）
