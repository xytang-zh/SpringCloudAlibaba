## Context

见 proposal.md - Why。核心问题链条：

1. `/home` 动态路由（HomeCenter）仅在 `router/index.ts` 的 `beforeEach` 守卫中懒注册（`ensureDynamicRoutes`）。
2. 登录用户停留在首页 `/` 时点击任一 `/home/*` 入口 → `push('/home/*')`。
3. HomeCenter 未注册 → 路径匹配到兜底路由 `/:pathMatch(.*)*`（`redirect: '/'`）→ 目标变为 `/`。
4. 当前已在 `/`，vue-router 4 判定为重复导航并**短路**：`beforeEach` 不执行，仅 `afterEach` 触发，导航静默失败。
5. 守卫里的注册逻辑永远无机会运行 → 动态路由永不注册 → 所有 `/home/*` 点击无反应。

已通过浏览器实测验证：`appRouter.push('/home')` 时守卫未执行（仅 `AFTER:/`），HomeCenter 未注册；直接输入 URL `/home/profile` 能正常进入（初载 currentRoute 为 START，不短路）。

## Goals / Non-Goals

**Goals**
- 修复「首页点击 `/home/*` 入口无反应」：动态路由在用户点击前已注册。
- 保证 `fetchMenus` 失败不阻断导航（不白屏/无响应）。
- 同步数据库 `system_menu.component` 为最新业务域路径，消除动态路由组件全部回退到个人资料页的问题。

**Non-Goals**
- 不改变菜单模型、接口契约、登录认证逻辑。
- 不处理 messages 等独立布局页。
- 不重写动态路由设计（仍为「菜单驱动 + addRoute」），仅修正注册时机与防御。

## Decisions

### D1：启动时按登录态预注册动态路由（主修复）

在 `main.ts` 中 `app.use(createPinia())` 与 `app.use(router)` 之后，若 `getToken()` 非空，异步调用从 `router/index.ts` 导出的 `ensureDynamicRoutes()` 完成菜单拉取与 `/home` 注册。

- 理由：`/home/*` 路由在用户任何点击前已存在，`push('/home/*')` 直接匹配，绕开「未注册 → 兜底 → 重复导航短路」。
- 备选方案被否：
  - 守卫内修复：短路时守卫根本不执行，无法在守卫内解决。
  - 修改兜底路由 `/:pathMatch(.*)*` 不 redirect：会破坏公开页兜底语义，且仍需守卫处理未注册路径。
- 细节：`ensureDynamicRoutes` 内部 `fetchMenus` 用 try-catch 包裹，失败时仅打印告警并注册空 `/home` 父路由（`redirect: '/home/profile'`），不阻断启动。

### D2：守卫保留懒注册作为兜底（双保险）

`beforeEach` 中「已登录访问 `/home` 且 HomeCenter 未注册时补注册」逻辑保留，但改为 try-catch 包裹：注册失败时返回 `{ path: '/login', query: { redirect: to.fullPath } }` 而非抛异常中断导航。

- 理由：覆盖「token 在运行时才出现」（如登录后路由 push）等预注册未覆盖的边界场景；失败降级到登录页优于无响应。
- 备选：失败时停留在原页（return false）——对已登录且菜单拉取失败的用户，回登录页更符合「登录态不可用」语义。

### D3：`lazyServiceView` 恢复真实组件映射

数据库 `component` 同步为 `home/Profile`、`article/Write` 等新值后，`serviceViewLoaders['../views/{component}.vue']` 命中真实组件；`home/Profile.vue` 回退仅作最后兜底保留。

### D4：数据库 component 同步（增量 UPDATE + 幂等清理）

`script/sql/mysql/04-sca-system-tables.sql` 增补显式 `UPDATE` 语句（表头 `SET NAMES utf8mb4;`）：

```sql
-- 菜单组件路径迁移：dashboard/* → 业务域路径（幂等，可重复执行）
UPDATE system_menu SET component = 'home/Profile'    WHERE id = 2101;
UPDATE system_menu SET component = 'home/Password'   WHERE id = 2102;
UPDATE system_menu SET component = 'article/MyArticles' WHERE id = 2103;
UPDATE system_menu SET component = 'article/Drafts'  WHERE id = 2104;
UPDATE system_menu SET component = 'article/Write'   WHERE id = 2105;
UPDATE system_menu SET component = 'home/Favorites'  WHERE id = 2107;
UPDATE system_menu SET component = 'home/Likes'      WHERE id = 2108;
UPDATE system_menu SET component = 'comment/MyComments' WHERE id = 2109;
UPDATE system_menu SET component = 'home/Follows'    WHERE id = 2110;
UPDATE system_menu SET component = 'home/History'    WHERE id = 2112;
UPDATE system_menu SET component = 'system/UserList' WHERE id = 2113;
UPDATE system_menu SET component = 'comment/Manage'  WHERE id = 2115;
UPDATE system_menu SET component = 'stats/Stats'     WHERE id = 2116;
UPDATE system_menu SET component = 'monitor/Monitor' WHERE id = 2117;
```

已有的 `DELETE FROM system_menu WHERE id IN (2114, 3006, 3007);` 与 `UPDATE system_menu SET component = 'comment/Manage' WHERE id = 2115;` 保留（幂等）。已初始化环境人工重放本脚本完成同步。

- 理由：现有 `INSERT ... ON DUPLICATE KEY UPDATE update_time` 只更新 update_time，无法覆盖 component 新值，必须用显式 UPDATE。
- 备选：整库重建（`docker compose down -v`）——会丢数据，且不适用于运行中环境。

## Risks / Trade-offs

- [预注册在启动时多一次 `/menus/my` 请求] → 仅已登录用户触发，且与现有「进入受保护页时拉取」等价，可接受；启动异步不阻塞首屏渲染。
- [`fetchMenus` 慢导致预注册晚于用户点击] → 点击时由 D2 守卫兜底补注册，双保险保证最终可达。
- [数据库脚本人工重放遗漏] → 在 tasks 中明确执行命令与验证 SQL；重放幂等，可重复执行。
- [`home/Profile.vue` 兜底仍可能短暂兜错页] → 仅当后端菜单新增 component 未同步时才触发，属可控降级。

## Migration Plan

1. 前端改动（D1/D2/D3）后，`pnpm dev` 热更新即可生效；已登录用户刷新页面后点击验证。
2. 数据库同步（D4）：执行 `docker exec -i blog-mysql mysql -uroot -proot < script/sql/mysql/04-sca-system-tables.sql`（含 `SET NAMES utf8mb4;`），或由运维人工重放。
3. 回滚：前端改动回退 git 提交即可；数据库脚本幂等，重放无副作用。

## Open Questions

无（方案已由浏览器实测闭环验证）。