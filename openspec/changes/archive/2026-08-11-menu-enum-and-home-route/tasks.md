# 菜单类型字符串枚举化与个人主页 /home 迁移 — 实施任务

## 1. 数据脚本：system_menu 表结构与菜单数据（script/sql/mysql/04-sca-system-tables.sql）

- [x] 1.1 `system_menu` 建表：`menu_type` 列定义由 `SMALLINT` 改为 `VARCHAR(16)`，删除 `menu_scope` 列定义
  - 文件：`script/sql/mysql/04-sca-system-tables.sql`
  - 验收：建表语句无 `menu_scope` 列、`menu_type` 为 `VARCHAR(16)`
- [x] 1.2 删除首页公开菜单 INSERT（id 1001-1005，含"首页/关注/收藏/历史"）
  - 文件：`script/sql/mysql/04-sca-system-tables.sql`
  - 验收：脚本中无 `menu_scope=1` 的菜单数据
- [x] 1.3 个人主页分组目录 `menu_type` 改 `'DIRECTORY'`，菜单叶子 `menu_type` 改 `'MENU'`，叶子 `path` 全部由 `/dashboard/*` 改 `/home/*`
  - 文件：`script/sql/mysql/04-sca-system-tables.sql`
  - 验收：目录/叶子 `menu_type` 为枚举字符串；`path` 无 `/dashboard` 前缀
- [x] 1.4 按钮权限点 `menu_type` 改 `'BUTTON'`（3001-3008）
  - 文件：`script/sql/mysql/04-sca-system-tables.sql`
  - 验收：按钮权限点 `menu_type='BUTTON'`，`perms` 不变
- [x] 1.5 在脚本注释中补充"已有库手工迁移 SQL"：`ALTER TABLE ... MODIFY menu_type VARCHAR(16)` + `UPDATE` 映射（1→DIRECTORY、2→MENU、3→BUTTON）+ `ALTER TABLE ... DROP COLUMN menu_scope` + 删除公开菜单数据
  - 文件：`script/sql/mysql/04-sca-system-tables.sql`
  - 验收：注释含可直接复制的迁移 SQL

## 2. 后端：MenuType 枚举与实体/VO 类型（spring-cloud-system）

- [x] 2.1 新建枚举 `com.xytang.system.enums.MenuType`：`DIRECTORY`/`MENU`/`BUTTON`，code 与 name 一致，用 `@EnumValue` 标注 code
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/enums/MenuType.java`
  - 验收：`mvn clean compile -pl spring-cloud-system -am` 通过
- [x] 2.2 `Menu` 实体：`menuType` 由 `Integer` 改为 `MenuType`（`@EnumValue` 映射列值），删除 `menuScope` 字段
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/entity/Menu.java`
  - 验收：实体无 `menuScope`，`menuType` 为 `MenuType`
- [x] 2.3 `MenuVO.menuType` 由 `Integer` 改为 `MenuType`
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/vo/MenuVO.java`
  - 验收：`mvn clean compile -pl spring-cloud-system -am` 通过

## 3. 后端：菜单查询与接口清理（spring-cloud-system）

- [x] 3.1 `MenuMapper`：删除 `selectByScope`；`selectByUserId` 的 `menu_type IN (1,2)` 改为 `IN ('DIRECTORY','MENU')`；`selectPermsByUserId` 的 `menu_type = 3` 改为 `= 'BUTTON'`
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/mapper/MenuMapper.java`
  - 验收：无 `menu_type IN (1,2)` / `= 3` 残留
- [x] 3.2 `MenuServiceImpl`：删除 `listPublicMenus` 与 `baseMapper.selectByScope(1)` 调用；`buildTree` 目录/叶子判断改枚举
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/service/impl/MenuServiceImpl.java`
  - 验收：`grep -rn "listPublicMenus\|selectByScope" spring-cloud-system` 无残留
- [x] 3.3 `MenuController`：删除 `publicMenus()` 与 `/public` 映射
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/controller/MenuController.java`
  - 验收：`grep -rn "menus/public\|publicMenus" spring-cloud-system` 无残留
- [x] 3.4 后端测试与编译验证
  - 文件：`spring-cloud-services/spring-cloud-system` 相关测试
  - 验收：`mvn clean test -pl spring-cloud-system -am` 全部通过

## 4. 后端：接口验证

- [x] 4.1 重建库（`docker compose down -v` 后重放 SQL）或对已有库执行迁移 SQL，启动 system 服务
  - 验收：`system_menu` 无 `menu_scope` 列，`menu_type` 为枚举字符串
- [x] 4.2 curl `/api/system/menus/my`：返回树节点 `menuType` 为 `DIRECTORY`/`MENU` 字符串；`/api/system/menus/public` 返回 404/不存在
  - 验收：接口行为符合 menu-model 规格
- [x] 4.3 权限点校验仍生效：普通用户调用审核类接口返回业务码 403
  - 验收：BUTTON 权限点（`menu_type='BUTTON'`）查询与校验正常

## 5. 前端：类型与 API（@sca/types、@sca/api）

- [x] 5.1 `MenuVO.menuType` 由 `number` 改为联合类型 `'DIRECTORY' | 'MENU' | 'BUTTON'`，并导出 `MenuType` 类型别名
  - 文件：`vue-web-ui/packages/types/src/system.ts`
  - 验收：`pnpm typecheck` 通过
- [x] 5.2 `@sca/api` 的 `menu.ts` 删除 `fetchPublicMenus`
  - 文件：`vue-web-ui/packages/api/src/services/menu.ts`
  - 验收：`grep -rn "fetchPublicMenus" vue-web-ui` 无残留

## 6. 前端：组件改造（SideMenu/NavBar/PublicLayout）

- [x] 6.1 `SideMenu`：分组判断 `n.menuType === 'DIRECTORY'`，叶子过滤 `c.menuType === 'MENU'`
  - 文件：`vue-web-ui/src/components/SideMenu.vue`
  - 验收：点击目录不触发路由跳转，点击菜单正常跳转
- [x] 6.2 `NavBar`：`goProfile` 跳 `/home`；`goWrite` redirect `/home/write`；汉堡图标仅 `route.path.startsWith('/home')` 时显示（公开页隐藏）
  - 文件：`vue-web-ui/src/components/NavBar.vue`
  - 验收：未登录点击加号/消息跳登录页（带 redirect）；已登录头像跳 `/home`；公开页无汉堡图标，`/home` 页有
- [x] 6.3 `PublicLayout`：删除 `publicMenus` 拉取与 `<SideMenu>` 渲染，收敛为「顶栏 + 内容区」单栏布局
  - 文件：`vue-web-ui/src/layouts/PublicLayout.vue`
  - 验收：公开页无左侧菜单栏；`grep -rn "fetchPublicMenus\|publicMenus" PublicLayout.vue` 无残留

## 7. 前端：路由迁移与公开页面收敛（router/index.ts + dashboard 视图）

- [x] 7.1 `router/index.ts`：动态路由父路径 `/dashboard` 改 `/home`（name 用 `HomeCenter` 避开公开 `Home`）、`redirect: '/home/profile'`、`toRouteName` 前缀 `Home-`、`node.path.replace(/^\/home\/?/, '')`、`ensureDynamicRoutes` 判据 `router.hasRoute('HomeCenter')`、守卫 `to.path.startsWith('/home')`
  - 文件：`vue-web-ui/src/router/index.ts`
  - 验收：`grep -rn "/dashboard" vue-web-ui/src/router/index.ts` 无残留
- [x] 7.2 删除公开子路由 `/follows`、`/favorites`、`/history` 及其视图 `views/Follows.vue`、`views/Favorites.vue`、`views/History.vue`
  - 文件：`vue-web-ui/src/router/index.ts`、`vue-web-ui/src/views/Follows.vue`、`Favorites.vue`、`History.vue`
  - 验收：`grep -rn "Follows\b\|Favorites\b\|History\b" vue-web-ui/src/router/index.ts` 无公开路由残留；`pnpm build` 通过
- [x] 7.3 dashboard 视图内部跳转 `/dashboard/*` 改 `/home/*`（Write/MyArticles/Drafts）
  - 文件：`vue-web-ui/src/views/dashboard/Write.vue`、`MyArticles.vue`、`Drafts.vue`
  - 验收：`grep -rn "/dashboard" vue-web-ui/src` 无残留

## 8. 端到端验证

- [ ] 8.1 游客：打开首页无左侧菜单、无汉堡图标；点击加号/消息跳转登录页并登录后回跳对应页
  - 验收：符合 public-browse 规格
- [ ] 8.2 登录：`root/Abcd1234` 登录后头像跳 `/home`；左侧菜单按枚举渲染，点击 DIRECTORY 目录不跳转、点击 MENU 菜单跳 `/home/*`；BUTTON 权限点不渲染为菜单
  - 验收：符合 dashboard / menu-model 规格
- [ ] 8.3 角色：`root` 全菜单（含系统管理/运维）、`alice01`(USER) 仅用户中心菜单
  - 验收：角色化菜单渲染正确
- [x] 8.4 `pnpm typecheck && pnpm build` 与 `mvn clean test -pl spring-cloud-system -am` 全部通过
  - 验收：前后端构建/测试无报错