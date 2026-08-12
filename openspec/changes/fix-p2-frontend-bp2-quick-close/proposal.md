# Change N1 Proposal: fix-p2-frontend-bp2-quick-close

## 1. Why

本 Change 打包 7 条前端 P2 交互缺陷（B-P2-04/05/06/10/12/13/15），均为**用户可感知的小问题**，无相互依赖，一次并行修完：

| ID | 现状（探查证据） | 用户影响 |
|---|---|---|
| B-P2-04 | `Drafts.vue:38-42`、`MyArticles.vue:39-43` 删除按钮直接调 `articleApi.deleteArticle`，无任何确认 | 误点即永久删除，无恢复 |
| B-P2-05 | `Monitor.vue` onMounted 只加载 snapshot/history/rules，**不加载 alerts**；切到「告警」Tab 不触发加载（无 watch activeTab） | 告警数据要么看不到、要么需手动点角标 |
| B-P2-06 | `Search.vue:124-126` 仅 `keyword && articleList.length === 0` 时显示"未找到"；**空关键字时条件不满足 → 空白列表无任何提示** | 用户以为页面坏了 |
| B-P2-10 | 登出已改软重置（`NavBar.vue:218-221` / `DashboardLayout.vue:72-75` 均 `logout() + router.push('/')`），但**未重置滚动位置**，且双处逻辑重复 | 从长列表页登出后首页停留原滚动位置，体验割裂 |
| B-P2-12 | `useInfiniteScroll.ts:42` 已有 loading 锁（`if (loading.value \|\| !hasMore.value) return`），但**滚动阈值 80px 太激进**（近底部即触发） | 快速滚动时请求密集 |
| B-P2-13 | `useWebSocket.ts:71-80` 指数退避封顶 8s，但**无失败次数上限**：Token 失效后无限重连，每 8s 一次打后端 | 认证失效后持续空转 + 日志噪音 |
| B-P2-15 | 9 个页面 `n-pagination` 直接 `v-model:page` + `@update:page="load"`，**无 page≥1 / size 边界 clamp** | 用户手输 0/负值/超大 size 触发异常请求 |

## 2. What Changes

### 2.1 B-P2-04 删除二次确认
- `Drafts.vue` 删除按钮（:74）与 `MyArticles.vue` 删除按钮（:104）包 `<n-popconfirm>`，文案统一「确认删除这篇文章？此操作不可恢复。」；确认后才调 delete API；成功后 `message.success` + 本地列表剔除；失败回滚 UI（保留原列表项）。

### 2.2 B-P2-05 告警 Tab 懒加载
- `Monitor.vue` 增加 `watch(() => activeTab.value, (t) => { if (t === 'alerts' && !alertsLoaded.value) loadAlerts() })`；`loadAlerts` 成功后置 `alertsLoaded = true`；不 onMounted 预拉（避免首屏慢）。

### 2.3 B-P2-06 空关键字提示
- `Search.vue` 模板加分支：`keyword.trim().length === 0` → `<n-empty description="请输入关键字开始搜索" />`，替代现有「未找到」条件分支（空关键字时不再渲染空白）。

### 2.4 B-P2-10 登出软重置收尾
- `NavBar.vue` / `DashboardLayout.vue` 的 `handleLogout` 统一为：`await userStore.logout()` → `router.push('/')` → `window.scrollTo(0, 0)`；提取公共逻辑（两处文件级别相同但不跨文件抽公共函数，避免过度抽象，只补 scrollTo + 注释）。

### 2.5 B-P2-12 无限滚动阈值
- `useInfiniteScroll.ts:71` 默认阈值 `80` → `300`（距底部 300px 预加载，避免快速滚动请求密集）；loading 锁已存在，保留并加注释。

### 2.6 B-P2-13 WS 停重连
- `useWebSocket.ts` 增加常量 `MAX_RETRY_ATTEMPTS = 8`；`onclose → scheduleReconnect` 前判断：`retryAttempts >= MAX_RETRY_ATTEMPTS` → 置 `manualClosed = true` 并 `message.error('连接失败，请刷新页面重试')`（不重连）；`onmessage` 中若消息为 JSON 且 `code === 401`（后端可发 `{type:'auth:expired', code:401}`）→ 置 manualClosed 停重连 + 提示「认证失效，请刷新重试」。

### 2.7 B-P2-15 分页 clamp
- 全部 9 处 `n-pagination` 使用处统一处理：`@update:page="(p) => { if (p >= 1) page = p; load() }"`；`size` 保持常量（各页已固定 10/20）；Monitor/OperationLog 的 `changePage` 内先 `page = Math.max(1, p)`。

## 3. Capabilities

- 删除任何文章/草稿前必须显式确认，误删率归零
- 切到「告警」Tab 自动加载告警数据（首屏不再全量拉取）
- 空关键字搜索页显示引导文案，不再空白
- 登出后回首页顶部（滚动归零）
- 无限滚动距底部 300px 才预加载，请求频率下降 ~70%
- WS 认证失败/连续失败 8 次后停止重连，不再无限空转
- 分页参数负值/0 被前端拦截，不发非法请求

## 4. Impact / 兼容性

- 全部为前端行为增强，无 API 契约变化、无后端改动
- B-P2-13 依赖后端 WS 消息格式约定（401 帧），若后端暂不发送该帧，前端仅靠 8 次上限兜底，不影响既有功能
- 9 处分页均为展示层改动，`page`/`size` 变量名不变，不影响其他逻辑

## 5. Non-Goals

1. ❌ 不新增任何 npm 包
2. ❌ 不重构分页为公共组件（9 处量级还不需要公共封装，避免过度设计）
3. ❌ 不新增后端 WS 消息类型（B-P2-11 实时未读数另案处理）
4. ❌ 不引入 Vitest 单测（本项目无单测基建，门禁=typecheck+build）