# Change N1 Design: fix-p2-frontend-bp2-quick-close

## Context

### 前端红线（TS strict，与 L/K 系列一致）
1. 禁止 `any`（未知类型用 `unknown` + 收窄）；catch 变量必须命名
2. 禁止裸 `catch {}`（必须注释「静默合法」或命名变量）
3. 禁止新增 npm 包
4. 禁止硬编码色值（本 Change 不涉色值）
5. 分支必须 `{}` 大括号

### 现状证据（探查 file:line）

| ID | 文件 | 锚点 |
|---|---|---|
| B-P2-04 | `src/views/article/Drafts.vue` | `:38-42 handleDelete`、`:74` 删除按钮 |
| B-P2-04 | `src/views/article/MyArticles.vue` | `:39-43`、`:104` 删除按钮 |
| B-P2-05 | `src/views/monitor/Monitor.vue` | `:360` `<n-tabs v-model:value="activeTab">`、`:317-346` onMounted、`:160-173 loadAlerts` |
| B-P2-06 | `src/views/Search.vue` | `:19 keyword`、`:25-33 emptyPage`、`:124-126` 未找到文案 |
| B-P2-10 | `src/components/NavBar.vue` | `:218-221 handleLogout` |
| B-P2-10 | `src/layouts/DashboardLayout.vue` | `:72-75 handleLogout` |
| B-P2-12 | `src/hooks/useInfiniteScroll.ts` | `:32 loading`、`:42` loading 锁、`:71` threshold=80 |
| B-P2-13 | `src/hooks/useWebSocket.ts` | `:28 manualClosed`、`:30 retryAttempts`、`:71-80 scheduleReconnect`、`:93-96 onmessage` |
| B-P2-15 | 9 处 `n-pagination` | Drafts:82 / MyArticles:114 / MyComments:66 / Favorites:46 / Follows:90 / Manage:120 / Likes:46 / Monitor:490 / OperationLog:128 |

## Goals

- **G1**：所有删除操作（2 处）有二次确认，删除成功提示、失败回滚
- **G2**：Monitor 告警 Tab 懒加载自动触发
- **G3**：Search 空关键字有引导提示
- **G4**：登出软重置 + 滚动归零（两处统一）
- **G5**：无限滚动阈值 300px
- **G6**：WS 连续失败 8 次 / 401 帧停重连
- **G7**：全站分页参数 clamp

## Decisions

### D1: B-P2-04 用 `<n-popconfirm>`（对齐 B-P0-04 UserList 既有模式）
参照 `src/views/system/UserList.vue:344-384` 的 NPopconfirm 写法，保持全站一致。删除成功后从本地 `list`/`drafts` ref 中 filter 掉该项（不整页刷新，保留滚动位置）；失败 `message.error` 且列表不变。

### D2: B-P2-05 用 `alertsLoaded` 标志防重复加载
切换离开再切回不对重复请求（`alertsLoaded` 只置 true 一次）。对齐 Monitor 现有 `changePage` 刷新逻辑：切 Tab 只触发首次加载，翻页仍走 `changePage`。

### D3: B-P2-06 空关键字分支优先
模板顺序：① 空关键字 → 引导提示；② 有关键字但结果空 → 未找到；③ 有结果 → 列表。`keyword` 是 `computed(() => route.query.q)`，`keyword.trim().length === 0` 判断即可。

### D4: B-P2-10 只补 `window.scrollTo(0, 0)`
现状已软重置（logout + router.push），历史 `window.location.href='/'` 硬跳转已不存在。本 Change 只在两处 `handleLogout` 的 `router.push('/')` 后补 `window.scrollTo(0, 0)`，并加注释统一语义。不抽公共函数（2 处不值得）。

### D5: B-P2-12 阈值 `80 → 300`
`useInfiniteScroll.ts:71` `const threshold = options.threshold ?? 80` → `?? 300`。loading 锁已存在（:42），不改动，仅补注释说明「并发安全：loading 锁 + hasMore 双守卫」。

### D6: B-P2-13 重连上限常量 + 401 帧识别
```
const MAX_RETRY_ATTEMPTS = 8
onclose: if (manualClosed) return
  if (retryAttempts >= MAX_RETRY_ATTEMPTS) { manualClosed = true; message.error('连接失败，请刷新页面重试'); return }
  scheduleReconnect()
onmessage: 解析 data，若 JSON 含 code===401 → manualClosed = true + message.error('认证失效，请刷新重试')
```
`message` 用 Naive UI `createDiscreteApi`（useWebSocket 是纯 composable，无组件上下文，参照 Monitor.vue 的 discrete 用法）。

### D7: B-P2-15 逐页 clamp（不抽公共组件）
9 处分页分散在 7 个页面 + 2 个管理页，结构都形如 `@update:page="load"`。统一改为箭头函数 guard：`@update:page="(p: number) => { if (p >= 1) page = p; load() }"`。Manage/OperationLog 的 `changePage` 函数内第一行加 `page = Math.max(1, p)`。size 均为常量无需 clamp；UserList 走 n-data-table 自带分页，其 `onPageChange` 内同样 guard。

## 门禁

- `cd vue-web-ui && pnpm typecheck`（0 error）
- `cd vue-web-ui && pnpm build`（成功，确认 UnoCSS class 解析无遗漏）
- `pnpm lint` 历史遗留 exit 2 属 ESLint v9 缺配置，非本 Change 责任，可忽略

## 三章两拍验收

### 三章（静态断言）
- 章 1：`grep -n "n-popconfirm" src/views/article/Drafts.vue src/views/article/MyArticles.vue` 命中；删除函数内无直接 `deleteArticle(` 裸调（都在 confirm 回调内）
- 章 2：`grep -n "watch(() => activeTab" src/views/monitor/Monitor.vue` 命中；`grep -n "alertsLoaded"` 存在
- 章 3：`grep -n "请输入关键字" src/views/Search.vue` 命中；`grep -n "scrollTo" src/components/NavBar.vue src/layouts/DashboardLayout.vue` 命中；`useInfiniteScroll.ts` threshold 为 300；`useWebSocket.ts` 出现 `MAX_RETRY_ATTEMPTS` 与 `code === 401`

### 两拍（浏览器手测）
- 拍 1：登录 → 草稿箱删一篇 → 弹确认框 → 取消不删 / 确认删除 → success 提示 + 列表移除；MyArticles 同样
- 拍 2：断开 WS 后端（停 monitor 服务）→ Monitor 页连接失败 → 重试 8 次后弹「连接失败」且不再重连（Network 面板无新 WS 请求）；改造成功能正常

### 冲突文件提示
DashboardLayout.vue 与 N2（A-P2-04 空 style 核查）可能都涉及，但 N2 该条为「核查/勾选」，无写冲突；NavBar.vue 与 N2（A-P1-05 字号）都改，注意分开提交时用 `git add` 指定文件。