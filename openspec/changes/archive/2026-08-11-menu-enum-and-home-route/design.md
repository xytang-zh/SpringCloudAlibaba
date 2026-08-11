# 菜单类型字符串枚举化与个人主页 /home 迁移 — 技术设计

## Context

现状约束（详见 proposal.md 之 Why）：

- `system_menu` 表 `menu_type` 为 `SMALLINT`（1=目录/2=菜单/3=按钮），`menu_scope` 为 `SMALLINT`（1=首页公开/2=个人主页）；表结构与种子数据全部写在 `script/sql/mysql/04-sca-system-tables.sql`（`CREATE TABLE IF NOT EXISTS`，本地 MySQL 容器 initdb 执行）。**system 服务未引入 Flyway**，无迁移脚本目录。
- 菜单接口：`GET /api/system/menus/public`（游客公开）、`GET /api/system/menus/my`（登录按角色）。
- 后端 `Menu` 实体 `menuType: Integer`、`menuScope: Integer`；`MenuVO.menuType: Integer`；`MenuMapper` 用 `menu_type IN (1,2)` / `menu_type = 3` 查询。
- 前端 `MenuVO.menuType: number`；`SideMenu` 按 `menuType===1/2` 分组；`router` 动态路由父路径 `/dashboard`、`node.path.replace(/^\/dashboard\/?/, '')`、按 `menuType===2` 生成子路由；`NavBar` 头像跳 `/dashboard`、写文章 redirect `/dashboard/write`；`PublicLayout` 拉 `/menus/public` 渲染左侧菜单。
- 顶部路由 name 已占用 `Home`（公开首页），`/home` 动态路由的 name 必须避开。
- 雪花 ID 序列化为 String；跨端契约按根 CLAUDE.md §4。

## Goals / Non-Goals

**Goals:**
- `menu_type` 收敛为字符串枚举 `DIRECTORY`/`MENU`/`BUTTON`，后端枚举 + 前端类型双端对齐。
- 删除 `menu_scope` 列、首页公开菜单数据、`/menus/public` 接口与前端 `fetchPublicMenus`。
- 个人主页路由前缀 `/dashboard` 整体迁移 `/home`（前端路由 + 后端菜单数据 `path`）。
- 首页移除左侧菜单栏（单栏布局），公开 `/follows`、`/favorites`、`/history` 路由删除，能力收敛个人主页。
- 顶栏行为：未登录点击加号/消息跳登录（带 redirect）、已登录头像跳 `/home`、公开页隐藏汉堡折叠图标。

**Non-Goals:**
- 不改 BUTTON 权限点与 `perms` 的权限校验语义（仅 SQL 取值改字符串）。
- 不做菜单在线管理页面。
- 不迁移 `/messages`、`/search`、详情页等独立布局页路径。
- 不引入 Flyway 迁移机制（保持 SQL 脚本初始化，已有库用手工迁移 SQL）。

## Decisions

### 决策 1：后端 `MenuType` 枚举 + 实体/VO 类型对齐

新建枚举 `com.xytang.system.enums.MenuType`（system 服务内，与 `Menu`/`MenuVO` 同域，契合扁平化偏好）：

```java
public enum MenuType {
    /** 目录：仅分组，不承载跳转 */
    DIRECTORY("DIRECTORY"),
    /** 菜单：承载路由跳转 */
    MENU("MENU"),
    /** 按钮：权限点，参与权限校验，不渲染为菜单 */
    BUTTON("BUTTON");
    // code = name；MyBatis-Plus @EnumValue 映射列值
}
```

- `Menu.menuType` 由 `Integer` 改为 `MenuType`，用 `@EnumValue` 注解映射列值（`menu_type` 列改 `VARCHAR(16)`）。
- `MenuVO.menuType` 同步改为 `MenuType`，Jackson 序列化为枚举 name（`"DIRECTORY"` 等）。
- 备选 A：实体字段保持 `String` + Service 层用枚举做常量校验 —— 类型不安全，弃用。
- 备选 B：放 common 公共层 —— 枚举仅 system 消费，下沉到 common 属过度抽象，弃用。
- 风险：MyBatis-Plus 3.5.9 对 `@EnumValue` 默认启用 `MybatisEnumTypeHandler`；若项目自定义了 `default-enum-type-handler` 需核对，写入 tasks 验证点。

### 决策 2：删除 `menu_scope` 与公开菜单

- `04-sca-system-tables.sql`：`system_menu` 建表去掉 `menu_scope` 列；`menu_type` 定义改 `VARCHAR(16)`；删除公开菜单 INSERT（id 1001-1005）；个人主页叶子 `path` 全部改 `/home/*`；按钮 INSERT 的 `menu_type` 改 `'BUTTON'`；目录/叶子 `menu_type` 改 `'DIRECTORY'`/`'MENU'`；`system_role_menu` 分配不变。
- 已有库迁移（提供一段手工 SQL）：`ALTER TABLE system_menu MODIFY menu_type VARCHAR(16)` + `UPDATE` 映射 1→DIRECTORY、2→MENU、3→BUTTON + `ALTER TABLE system_menu DROP COLUMN menu_scope` + 删除 `menu_scope` 相关公开菜单数据。
- 后端删除 `/menus/public` 链路：`MenuController.publicMenus()`、`MenuService.listPublicMenus()`、`MenuServiceImpl.listPublicMenus()`、`MenuMapper.selectByScope`。
- 前端删除 `fetchPublicMenus`，`PublicLayout` 不再拉取与渲染左侧菜单。

### 决策 3：个人主页路由前缀 `/dashboard` → `/home`

- 后端菜单数据 `path`：`/dashboard/profile` → `/home/profile` 等（见决策 2）。
- 前端 `router/index.ts`：
  - 动态路由父路径 `path: '/home'`，`redirect: '/home/profile'`；**name 用 `HomeCenter`**（避开公开首页已占用的 `Home`）。
  - `buildDashboardChildren`：`node.path.replace(/^\/home\/?/, '')`；`ensureDynamicRoutes` 判据 `router.hasRoute('HomeCenter')`；守卫 `to.path.startsWith('/home')`。
  - `dashboardViews = import.meta.glob('../views/dashboard/*.vue')` **保持不变**（后端 `component` 字段仍为 `dashboard/Profile`，仅 `path` 变化，避免大改）。
- `NavBar`：`goProfile` → `router.push('/home')`；`goWrite` redirect → `/home/write`。
- dashboard 视图内部跳转：`/dashboard/write|articles|drafts` → `/home/...`（Write.vue、MyArticles.vue、Drafts.vue）。
- 后端 `toRouteName` 前缀由 `Dashboard-` 改 `Home-`（可选，仅路由名，无对外影响）。

### 决策 4：首页单栏 + 公开关注/收藏/历史收敛

- `PublicLayout`：删除 SideMenu 渲染与 `publicMenus` 拉取，布局收敛为「顶栏 + 内容区」单栏；`useLayoutStore.sidebarCollapsed` 仅个人主页消费。
- `router/index.ts`：删除公开子路由 `/follows`、`/favorites`、`/history`；保留 `/`、`/search`、`/articles/:id`、`/users/:id`、`/messages`。
- 删除公开 `views/Follows.vue`、`views/Favorites.vue`、`views/History.vue`（个人主页 `dashboard/Follows.vue` 等保留，语义为"我的关注/我的收藏/浏览历史"）。
- `NavBar` 汉堡图标：`showSidebarToggle = computed(() => route.path.startsWith('/home'))`，公开页隐藏。

### 决策 5：`SideMenu`/`router` 按枚举判断

- `SideMenu`：`n.menuType === 'DIRECTORY'` 作为分组、children 过滤 `menus.filter(c => c.menuType === 'MENU')`；n-menu 的 group 类型天然不触发路由跳转，满足"目录点击不生效"。
- `router.buildDashboardChildren`：叶子条件 `node.menuType === 'MENU'`。
- `MenuMapper`：`selectByUserId` 的 `menu_type IN (1,2)` → `IN ('DIRECTORY','MENU')`；`selectPermsByUserId` 的 `menu_type = 3` → `= 'BUTTON'`。
- `MenuServiceImpl.buildTree`：目录/叶子判断同步改枚举。

## Risks / Trade-offs

- [已有库未重建，`CREATE TABLE IF NOT EXISTS` 不生效] → 提供手工迁移 SQL（MODIFY 列类型 + UPDATE 映射 + DROP 列），写入 tasks 与设计迁移说明。
- [`. /home` 与公开 `Home` 路由 name 冲突] → 动态路由 name 固定为 `HomeCenter`，`ensureDynamicRoutes` 用 `hasRoute('HomeCenter')` 判据。
- [MyBatis-Plus 枚举映射 handler 未生效时查询/插入报错] → 实现后跑 `mvn clean test -pl spring-cloud-system -am` 与 curl `/menus/my` 验证，确认 `@EnumValue` 生效。
- [公开 `Follows/Favorites/History` 删除影响未知引用] → tasks 中 `grep -rn` 全仓排查引用后删除。
- [参考 memory：源 `views/Follows`（关注内容流）与 `dashboard/Follows`（我的关注列表）语义不同] → 收敛后关注内容流不再有公开入口，符合"关注收敛个人主页"目标；若后续需要关注内容流可再补。

## Migration Plan

1. 数据：改 `script/sql/mysql/04-sca-system-tables.sql`（`menu_type` VARCHAR、删 `menu_scope`、删公开菜单、`path` 改 `/home/*`、枚举值）；`docker compose down -v` 重建或对已有库执行手工迁移 SQL。
2. 后端：`MenuType` 枚举 → `Menu`/`MenuVO` 类型 → `MenuMapper` SQL → `MenuServiceImpl` → `MenuController` 删 `/public` → `mvn clean test -pl spring-cloud-system -am`。
3. 前端：`@sca/types`（`MenuVO.menuType` 与 `MenuType` 联合类型）→ `@sca/api`（删 `fetchPublicMenus`）→ `SideMenu` → `NavBar` → `PublicLayout` → `router` → dashboard 视图内部跳转 → 删公开 `Follows/Favorites/History` → `pnpm typecheck`。
4. 验证：游客打开首页无左侧菜单、未登录点击加号/消息跳登录；`root/Abcd1234` 登录后头像跳 `/home`、菜单按枚举渲染、目录点击不跳转、BUTTON 不渲染；`alice01` 验证 USER 菜单；重放 Nacos 同步（若涉及）。

## Open Questions

- 公开 `views/Follows.vue`（关注内容流）删除后是否需要在个人主页补充"关注内容流"入口？当前以个人主页现有「我的关注」承载，不另做，可安全推迟。