# Design: Fix P1 Frontend Messages Route Auth (B-P1-06)

## 1. Context（背景与约束）

### C1. 技术栈基线
- 路由：Vue Router 4 + createWebHistory，路由守卫 beforeEach 全局统一拦截
- 登录态：`getToken()`（`@sca/utils` 包封装，读 localStorage/Pinia token 字段）
- 约定：所有受保护页 **必须** 满足以下至少其一：
  1. `meta.requiresAuth === true`（标准做法，对齐 `/home/*` 动态路由）
  2. 守卫中 `startsWith('/path-prefix')` 路径级兜底（动态路由/批量父路径场景）
- 跳转格式：`return { path: '/login', query: { redirect: to.fullPath } }`（对齐 L230 规范）

### C2. OpenSpec 三条红线（严格遵守）
1. 不新增任何 npm 包（零依赖）
2. 不修改 Messages.vue 及消息 API 调用（守卫前置拦截，组件层不可达）
3. title 文案「消息中心」与菜单 module-docs 消息中心描述对齐

### C3. 项目现存问题上下文
- `router/index.ts:L46-51` `/messages` 路由 meta **缺** `requiresAuth: true`
- 守卫 L229 仅检测 `to.meta.requiresAuth`，无路径级兜底
- 注释 L8、L223 将消息误归类为公开页，与实际业务语义矛盾（消息=用户私有数据）

### C4. 部署与回滚
- 纯前端变更：Vite 热更新，立即生效
- 回滚方案：删除 meta.requiresAuth + 注释 startsWith 判断，1 分钟恢复

## 2. Goals / Non-Goals

**Goals（本轮必须达成）**
- G1：meta.requiresAuth 补齐 — `/messages` 路由 meta 格式与 `profileFallbackRoute` L152-156 逐字段对齐
- G2：startsWith 双保险 — 守卫补 `to.path.startsWith('/messages')` 兜底，格式对齐 `/home/*` L238
- G3：注释校正 — L8 / L223 两处「消息」从公开页列表移除

**Non-Goals**
- NG1：不新增 `/messages/xxx` 子路由（见 proposal Non-Goals 1）
- NG2：不改造登录页回跳逻辑（已有 `redirect` query 机制，复用即可）
- NG3：不集成消息中心内部 Tab 切换（mentions/system 子功能）

## 3. Decisions（重要设计决策）

**D1. 修复方式：meta.requiresAuth + startsWith 双保险（而不是只用其中一种）**
- Rationale：
  - 单靠 meta：未来加子路由 `/messages/mentions` 时开发容易忘写 meta（回归风险）
  - 单靠 startsWith：与项目约定的「meta 标记路由属性」规范不一致（其他受保护路由均写 meta，不能搞特殊）
  - 双写：meta 是规范声明 + startsWith 是兜底保险，0 成本无冲突
- Alternatives：
  - 方案 A：仅写 meta → 未来加子路由可能漏（不推荐）
  - 方案 B：仅写 startsWith → 破坏 meta 约定一致性（不推荐）
- Tradeoffs：多写 2 行代码，换来未来免回归，ROI 极高

**D2. title 调整：「消息通知」→「消息中心」**
- Rationale：与 module-docs 导航「消息中心」命名统一；mentions/system 子功能扩展后语义更匹配
- Alternatives：保留原名「消息通知」→ 菜单与页面标题不一致（不推荐）

**D3. 注释校正范围：L8 + L223 两处**
- Rationale：两处注释均明确列出公开页清单包含「消息」，不修正会误导后续开发把消息当公开页用
- Alternatives：只改一处 → 另一处未来仍会误导（风险不可接受）

## 4. 三章两拍验收脚本（设计自检脚本）

### 4.1 第一章：路由定义静态检查
```powershell
cd d:\WorkSpace\Projects\sca-fullstack-lab\vue-web-ui
# 断言 1：/messages 路由 meta 含 requiresAuth: true
Get-Content src\router\index.ts | Select-String -Pattern "path: 'messages'" -Context 0,5
# 预期输出包含 "requiresAuth: true"

# 断言 2：守卫存在 startsWith('/messages') 双保险
Get-Content src\router\index.ts | Select-String -Pattern "startsWith.*messages"
# 预期至少 1 条命中

# 断言 3：注释中公开页列表不含"消息"字样
Get-Content src\router\index.ts | Select-String -Pattern "公开页|独立布局" -Context 0,1
# 预期输出清单 = 首页/搜索/详情/作者主页（不含消息）
```

### 4.2 第二章：路由拦截行为手工验证
```bash
# 步骤 1：登出状态（清空 localStorage token）
# 浏览器直接访问 http://localhost:5173/messages
# 预期：URL 立即变为 http://localhost:5173/login?redirect=%2Fmessages
#       登录页正常渲染，不进入 Messages.vue

# 步骤 2：在该登录页输入正确账号提交
# 预期：登录成功后自动跳回 /messages（redirect query 生效）
#       Messages.vue 正常渲染，消息列表加载

# 步骤 3：已登录状态直接访问 /messages
# 预期：直接进入消息中心（不重定向、不登录页）
```

### 4.3 第三章：质量门禁
```powershell
cd vue-web-ui
pnpm typecheck   # vue-tsc --noEmit → 0 error
pnpm lint        # ESLint → 0 error（如 lint 脚本存在）
```
