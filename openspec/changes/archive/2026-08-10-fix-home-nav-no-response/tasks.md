## 1. 前端：动态路由预注册

- [x] 1.1 `vue-web-ui/src/router/index.ts` 导出 `ensureDynamicRoutes`（当前为模块内私有函数），并使其 `fetchMenus` 用 try-catch 包裹：失败时 `console.error` 并注册空 `/home` 父路由（`redirect: '/home/profile'`），不抛异常
- [x] 1.2 `vue-web-ui/src/main.ts` 在 `app.use(createPinia())` 与 `app.use(router)` 之后，若 `getToken()` 非空则异步调用 `ensureDynamicRoutes()` 完成 `/home` 动态路由预注册

## 2. 前端：守卫兜底加固

- [x] 2.1 `vue-web-ui/src/router/index.ts` 的 `beforeEach` 中「已登录访问 `/home` 且 HomeCenter 未注册时补注册」逻辑用 try-catch 包裹：`ensureDynamicRoutes` 失败时返回 `{ path: '/login', query: { redirect: to.fullPath } }`，替代当前未捕获异常导致的导航中断
- [x] 2.2 确认 `lazyServiceView` 回退 `home/Profile.vue` 保留为最后兜底（数据库同步后应命中真实组件，无需改逻辑）

## 3. 数据库：菜单组件路径同步

- [x] 3.1 `script/sql/mysql/04-sca-system-tables.sql` 表头确保 `SET NAMES utf8mb4;`，在菜单种子段落后增补显式 `UPDATE system_menu SET component=... WHERE id=...`（2101/2102/2103/2104/2105/2107/2108/2109/2110/2112/2113/2115/2116/2117，新值见 design.md D4）
- [x] 3.2 确认 `DELETE FROM system_menu WHERE id IN (2114, 3006, 3007)` 与 `2115` 组件 UPDATE 保持幂等可重放

## 4. 验证

- [x] 4.1 数据库重放 `docker exec -i blog-mysql mysql -uroot -proot < script/sql/mysql/04-sca-system-tables.sql`，用 `SELECT id, component FROM system_menu WHERE id IN (2101,2103,2105,2110,2115)` 核对新值
- [x] 4.2 前端 `pnpm dev` 下用 admin 登录，从首页依次点击头像、写文章加号、我的主页/我的关注/我的收藏，确认均正常跳转对应 `/home/*` 页面
- [x] 4.3 确认各页面渲染真实组件（如 `/home/write` 显示撰写页而非个人资料回退页）、左侧菜单正常展示
- [x] 4.4 回归：未登录点击头像/加号仍引导登录；登出后顶栏恢复「登录」按钮