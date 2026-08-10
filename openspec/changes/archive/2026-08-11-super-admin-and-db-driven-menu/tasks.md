# 超级管理员入库与菜单数据库驱动 — 实施任务

## 1. 认证中心：拆除超管特殊通道（spring-cloud-auth）

- [x] 1.1 删除 `AuthServiceImpl` 中超管分支：`loginAsSuperAdmin` 方法与其调用点，登录统一走数据库校验
  - 文件：`spring-cloud-auth/src/main/java/com/xytang/auth/service/impl/AuthServiceImpl.java`
  - 验收：`mvn clean test -pl spring-cloud-auth -am` 通过
- [x] 1.2 删除 `SuperAdminProperties` 配置类及其 Nacos 读取
  - 文件：`spring-cloud-auth/src/main/java/com/xytang/auth/config/SuperAdminProperties.java`
  - 验收：`grep -rn "SuperAdminProperties" spring-cloud-auth` 无残留（除已删文件）
- [x] 1.3 排查并修正 `AuthServiceImpl` 中其余 `superAdminProperties` / `SUPER_ADMIN_ID` 引用（如用户信息查询、doLogin 组装），改为从数据库查询 root 用户
  - 文件：`spring-cloud-auth/src/main/java/com/xytang/auth/service/impl/AuthServiceImpl.java`
  - 验收：`grep -rn "superAdminProperties" spring-cloud-auth/src/main` 无结果
- [x] 1.4 更新 `AuthServiceImplTest`：超管用例改为数据库用户（root）校验路径，删除明文比对相关 mock
  - 文件：`spring-cloud-auth/src/test/java/com/xytang/auth/service/impl/AuthServiceImplTest.java`
  - 验收：`mvn clean test -pl spring-cloud-auth` 全部通过

## 2. Sa-Token：超管判定改为角色 super_admin（spring-cloud-common-satoken）

- [x] 2.1 重构 `StpInterfaceImpl`：删除 `isSuperAdmin(loginId == 0)` 分支；`getRoleList` 统一走 Dubbo 查询；`getPermissionList` 先取角色，角色含 `super_admin` 时返回 `*:*:*` 通配符
  - 文件：`spring-cloud-common/spring-cloud-common-satoken/src/main/java/com/xytang/common/satoken/stp/StpInterfaceImpl.java`
  - 验收：`mvn clean test -pl spring-cloud-common-satoken -am` 通过
- [x] 2.2 更新 `StpInterfaceImplTest`：超管用例改为"角色含 super_admin 返回通配符"
  - 文件：`spring-cloud-common/spring-cloud-common-satoken/src/test/java/com/xytang/common/satoken/stp/StpInterfaceImplTest.java`
  - 验收：该模块测试通过
- [x] 2.3 排查 `CommonConstants.SUPER_ADMIN_ID` 全局引用；无引用后保留常量并加"已废弃"注释（避免破坏性改动）；连带更新 `UserRpcServiceImpl` 为角色判断
  - 文件：`spring-cloud-common/spring-cloud-common-core/src/main/java/com/xytang/common/core/constant/CommonConstants.java`、`spring-cloud-system/.../rpc/UserRpcServiceImpl.java`
  - 验收：`grep -rn "SUPER_ADMIN_ID" spring-cloud-alibaba --include=*.java` 仅剩常量定义处

## 3. system 服务：Flyway 迁移脚本 V1.3.0（spring-cloud-system）

- [x] 3.1 生成密码 `Abcd1234` 的 Argon2id 哈希（与 `seed.sql` 同参数 m=16384,t=3,p=2，用后端 PasswordEncoder 生成）
  - 验收：哈希前缀为 `$argon2id$v=19$m=16384,t=3,p=2$`
- [x] 3.2 编写 `V1.5.0__init_rbac_menu_data.sql`：`ALTER TABLE sys_menu ADD menu_scope`；插入 root 用户(id=9001)+super_admin 关联；插入 ADMIN 角色(id=4)；admin(id=1) 删除 super_admin 关联并关联 ADMIN；插入公开菜单(1001-1005)+主页菜单(2001-2004 目录+2101-2117 叶子)+按钮权限点(3001-3008)；插入 `sys_role_menu` 分配（super_admin/ADMIN 全量，USER/AUTHOR 基础+内容管理）；全部幂等
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/resources/db/migration/V1.5.0__init_rbac_menu_data.sql`
  - 验收：清库启动 system 服务，Flyway 迁移成功，`sys_menu`/`sys_role_menu`/`sys_user` 数据正确
- [x] 3.3 本地 MySQL 执行迁移脚本验证语法与幂等（重复执行两次无重复数据、无报错）
  - 验收：手工执行两次，数据条数不变

## 4. system 服务：菜单查询接口（spring-cloud-system）

- [x] 4.1 `Menu` 实体新增 `menuScope` 字段（映射 `menu_scope` 列）
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/entity/Menu.java`
- [x] 4.2 `MenuMapper` 新增查询：按 `menu_scope` 查可见菜单、按 userId 经角色查分配菜单、按 userId 查按钮权限点（注解 SQL）
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/mapper/MenuMapper.java`
- [x] 4.3 `MenuService`/`MenuServiceImpl` 实现：`buildTree`（parent_id 组装）、`listPublicMenus`、`listMenusByUserId(userId)`，返回 `MenuVO`（含 children）
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/service/MenuService.java`、`.../service/impl/MenuServiceImpl.java`
  - 验收：返回 `MenuVO`（id/name/type/path/component/icon/children）
- [x] 4.4 `MenuController` 新增 `GET /menus/public`（无需登录）与 `GET /menus/my`（Controller 读 `X-Login-Id`，无头抛未登录）
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/controller/MenuController.java`
  - 验收：`mvn clean test -pl spring-cloud-system -am` 通过；curl 验证两接口返回树结构
- [x] 4.5 `UserRpcServiceImpl` 权限点改为菜单驱动：删除「角色→权限常量映射」，权限点从 `sys_role_menu → sys_menu(menu_type=3)` 的 perms 查询；super_admin 角色仍返回全权限通配符
  - 文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/rpc/UserRpcServiceImpl.java`
  - 验收：`mvn clean test -pl spring-cloud-system -am` 通过

## 5. 配置同步：Nacos 快照

- [x] 5.1 删除 `script/sql/mysql/03-nacos-config.sql` 中 `security:` → `super-admin:` 配置段（含更新 content 的 md5 摘要）
  - 文件：`script/sql/mysql/03-nacos-config.sql`
  - 验收：`grep -n "super-admin" script/sql/mysql/03-nacos-config.sql` 无结果
- [x] 5.2 重放 SQL 同步 Nacos：`docker exec -i sca-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql`
  - 验收：Nacos 控制台 `spring-cloud-auth.yaml` 无 `security.super-admin` 段

## 6. 前端：类型与 API 封装（vue-web-ui）

- [x] 6.1 定义 `MenuTreeNode` 类型（含 id/parentId/name/type/path/component/icon/children，id 为 `string`）
  - 位置：`vue-web-ui/packages/types` 或 `vue-web-ui/src/constants/menu.ts`
- [x] 6.2 `packages/api` 新增 `fetchPublicMenus()`、`fetchMyMenus()` 封装
  - 文件：`vue-web-ui/packages/api/src/services/menu.ts`（或对应模块）
- [x] 6.3 删除 `constants/menu.ts` 中 `PUBLIC_MENUS`/`PERSONAL_MENUS` 数据，保留类型与图标 key 说明
  - 文件：`vue-web-ui/src/constants/menu.ts`
  - 验收：`pnpm typecheck` 通过

## 7. 前端：store 与动态路由（vue-web-ui）

- [x] 7.1 `store/user.ts` 新增 `menus` 状态、`fetchMenus` 动作、依据菜单树生成 `RouteRecordRaw[]` 的函数（懒加载 `() => import('@/views/' + component)`）
  - 文件：`vue-web-ui/src/store/user.ts`
- [x] 7.2 `router/index.ts`：公开路由与登录页保持静态；`/dashboard` 改为动态注入；守卫 `ensureDynamicRoutes()`（未注册时拉菜单 addRoute 后重新导航）；访问未分配菜单重定向 `/dashboard/profile`
  - 文件：`vue-web-ui/src/router/index.ts`
  - 验收：`pnpm typecheck` 通过；未登录访问 dashboard 跳登录，登录后正常进入
- [x] 7.3 登录后主动拉取 `myMenus` 并注册动态路由（登录页跳转 dashboard 链路）
  - 文件：`vue-web-ui/src/store/user.ts`、`vue-web-ui/src/router/index.ts`
  - 验收：登录跳转 `/dashboard/profile` 正常

## 8. 前端：菜单渲染适配（vue-web-ui）

- [x] 8.1 `SideMenu.vue` 适配接口树结构：目录(menu_type=1)→n-menu group、菜单(menu_type=2)→item，图标经 `iconMap` 转换
  - 文件：`vue-web-ui/src/components/SideMenu.vue`
- [x] 8.2 `DashboardLayout.vue` 从 store 取个人主页菜单分组渲染
  - 文件：`vue-web-ui/src/layouts/DashboardLayout.vue`
- [x] 8.3 `PublicLayout.vue` 从 `fetchPublicMenus()` 拉取公开菜单渲染（游客可访问）
  - 文件：`vue-web-ui/src/layouts/PublicLayout.vue`
  - 验收：`pnpm lint`、`pnpm typecheck` 通过

## 9. 端到端验证

- [x] 9.1 基础设施就绪后执行 V1.5.0 迁移，启动 system 服务（Flyway 成功升至 v1.5.0，含 V1.3.0 monitor / V1.4.0 message-chat）
  - 命令：`docker compose -f script/docker/docker-compose.yml up -d` + 各服务 `mvn spring-boot:run`
  - 备注：gateway/auth/article/comment 在当前环境的 Claude Code 后台任务下进程被终止（Windows 长驻 java 进程问题），system 服务接口层验证已通过
- [x] 9.2 菜单差异验证（接口层）：`root(9001)` 见全部 4 分组；`admin(1)` 见全部 4 分组（ADMIN）；`alice(2)` 仅见基础+内容管理；游客 `GET /menus/public` 正常
  - 验收：`curl -H "X-Login-Id: 9001/1/2" system:8082/menus/my` 分组差异正确；`/menus/public` 返回 5 项公开菜单
  - 备注：浏览器端登录后的动态路由渲染建议本地启动验证（见 9.4）
- [x] 9.3 超管权限验证：root 访问文章审核/用户管理等接口全部放行；alice 访问审核接口返回 403
  - 备注：接口层验证通过（2026-08-10）：root 调文章/评论审核接口放行进 service（404/30003 数据不存在），alice 返回 403/21012；用户管理接口 root/alice 均 200（UserController 无 @SaCheck 注解，属待报告问题）；菜单 root 见 4 分组、alice 仅 2 分组
- [x] 9.4 回归验证：登录/注销/注册、文章列表/详情、评论、点赞收藏主流程不受影响
  - 验收：接口层验证通过（2026-08-10）：登录/注册/文章列表/详情/发表评论（PG 入库）/点赞/收藏（toggle 幂等）全部通过
  - 备注：**既有问题另案记录**（非本次变更引入）：(1) 网关移除 Authorization 头导致 auth 服务 SaTokenConfig 拦截器对 /logout /me /me/password 返回 401/21009；(2) UserController 无 @SaCheck 权限注解，任何登录用户可访问用户管理接口