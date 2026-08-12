## 1. 后端公共层：常量与通配符权限转移（spring-cloud-common）

- [x] 1.1 `spring-cloud-common-core` `CommonConstants.java`：删除 `SUPER_ADMIN_ROLE_CODE` / `SUPER_ADMIN_ROLE_ID` / `PERMISSION_LEVEL_SUPER_ADMIN`，`SUPER_ADMIN_PERMS` 改名 `ADMIN_PERMS`（值 `*:*:*`），注释更新为双角色模型（验收：`mvn checkstyle:check -pl spring-cloud-common/spring-cloud-common-core`）
- [x] 1.2 `LastSuperAdminException` 改名为 `LastAdminException`（`spring-cloud-common-core/exception/`），Javadoc 语义改为"最后一个管理员"（验收：编译通过，全库无 `LastSuperAdminException` 引用）
- [x] 1.3 `spring-cloud-common-satoken` `StpInterfaceImpl.java`：`getPermissionList` 中 `contains(SUPER_ADMIN_ROLE_CODE)` 改为 `contains(ADMIN_ROLE_CODE)`，返回 `ADMIN_PERMS`；Javadoc 同步（验收：`mvn test -pl spring-cloud-common/spring-cloud-common-satoken`）
- [x] 1.4 `spring-cloud-common-mybatis` `RbacContext.java`：`isSuperAdmin()` 改为 `isAdmin()`（角色含 `admin`），调用方同步（验收：全库 grep `isSuperAdmin` 无残留）
- [x] 1.5 `spring-cloud-common-satoken` 测试 `StpInterfaceImplTest.java`：super_admin 用例改为 admin（验收：`mvn test -pl spring-cloud-common/spring-cloud-common-satoken`）

## 2. system 服务：启动兜底与用户管理收敛（spring-cloud-system）

- [x] 2.1 `initializer/SuperAdminBootstrapInitializer.java` 类改名为 `AdminBootstrapInitializer.java`，`run()` 调 `userService.resetAdmin()`，日志前缀 `[Admin]`（验收：`mvn compile -pl spring-cloud-services/spring-cloud-system -am`）
- [x] 2.2 `UserService.java` / `UserServiceImpl.java`：`resetSuperAdmin()` 改名 `resetAdmin()`，账号 `admin123`、昵称「管理员」、明文密码 `Admin123456`、roleId=`ADMIN_ROLE_ID`；Redis 风控 Key 清除与控制台授权例外日志同步（验收：启动 system 服务日志出现 `[Admin] 已重置管理员凭据 -> 账号: admin123 | 明文密码: Admin123456`）
- [x] 2.3 `UserServiceImpl.java`：`guardLastSuperAdmin` 改名 `guardLastAdmin`，判定 `ADMIN_ROLE_ID(2)`，`update`/`delete`/`changeStatus` 三处调用与异常类型（`LastAdminException`）同步（验收：`mvn test -pl spring-cloud-services/spring-cloud-system`）
- [x] 2.4 `UserController.java` 与 `UserServiceImplTest.java`：`resetSuperAdmin`/`SuperAdmin` 引用改 `resetAdmin`/`Admin`；测试用例收敛 admin123（验收：`mvn test -pl spring-cloud-services/spring-cloud-system`）
- [x] 2.5 system 侧 DTO（`UserCreateDTO`/`UserUpdateDTO` 密码字段）：新增 `@Size(8,20)` + 至少三类字符 `@Pattern`（正则见 design §4），message 注明规则（验收：`mvn checkstyle:check -pl spring-cloud-services/spring-cloud-system`）

## 3. auth 服务：密码校验与 super_admin 清理（spring-cloud-auth）

- [x] 3.1 `RegisterDTO.java`：password 字段 `@Size(8,20)` + 至少三类字符 `@Pattern`，message 注明"8-20 位且大小写字母/数字/特殊符号至少三种"（验收：`mvn test -pl spring-cloud-auth`）
- [x] 3.2 `PasswordUpdateDTO.java`：newPassword 字段同样收敛为 8-20 位 + 至少三类字符 `@Pattern`（验收：`mvn checkstyle:check -pl spring-cloud-auth`）
- [x] 3.3 `LoginDTO.java`：password 仅 `@Size(8,20)` 对齐（不对存量密码做强字符校验）（验收：`mvn compile -pl spring-cloud-auth`）
- [x] 3.4 `AuthServiceImpl.java` / `AuthConstants.java` / `UserInfoVO.java` 及测试 `AuthServiceImplTest.java`：清理 `super_admin` 引用（登录角色含 admin 断言同步）（验收：grep `super_admin` 在 spring-cloud-auth 下无残留）

## 4. 数据库脚本收敛（script/sql/mysql）

- [x] 4.1 `04-sca-system-tables.sql`：admin 用户 id=1 改为 `admin123`/「管理员」/`Admin123456` Argon2id 哈希（实现时生成一次写死）；删除 root(9001) 行；删除 `super_admin` 角色行；`system_role_menu` 原 role_id=1 绑定并入 role_id=2 并删除 role_id=1 行；注释三角色→双角色（验收：`docker compose -f script/docker/docker-compose.yml down -v && up -d` 后 `SELECT * FROM system_role` 仅 admin/user 两行）
- [x] 4.2 `07-sca-seed.sql`：`UPDATE system_user WHERE id=1` 密码哈希改 `Admin123456`、昵称「管理员」；文件头注释同步（验收：种子重放后 `SELECT username,nickname FROM system_user WHERE id=1` 返回 admin123/管理员）

## 5. 前端：密码规则与角色枚举（vue-web-ui）

- [x] 5.1 `src/views/Login.vue`：`PASSWORD_PATTERN` 改为 8-20 位 + 至少三类字符（JS 正则见 design §4），登录/注册两条 message 同步为「密码 8-20 位，且大小写字母、数字、特殊符号至少三种」（验收：`pnpm typecheck`）
- [x] 5.2 `src/views/home/Password.vue`：新密码校验逻辑改为 8-20 位 + 至少三类字符，错误提示同步（验收：`pnpm typecheck`）
- [x] 5.3 `src/views/system/UserList.vue`：重置密码弹窗输入校验（长度与字符类型）同步；角色相关展示删除「超级管理员」选项（验收：`pnpm typecheck`）
- [x] 5.4 `packages/types/src/system.ts` / `auth.ts`：删除 `SUPER_ADMIN` 角色枚举与类型（验收：`pnpm typecheck`）
- [x] 5.5 全前端 grep `super_admin`/`SUPER_ADMIN` 清理：`CommentPanel.vue`、`NavBar.vue` 等组件中角色判断改为 `admin`（验收：`grep -ri "super_admin" vue-web-ui/src` 无残留）

## 6. 全库清理与总体验证

- [x] 6.1 全仓 grep `super_admin` / `SUPER_ADMIN` / `resetSuperAdmin` / `SuperAdminBootstrapInitializer` / `LastSuperAdmin`：剩余引用逐一收敛（含 openspec/specs 已由本变更 delta 覆盖，主 spec 待归档时更新）（验收：除 openspec archive 与迁移说明外无残留）
- [x] 6.2 后端聚合编译：`mvn clean install -DskipTests`（验收：BUILD SUCCESS，checkstyle 通过）
- [x] 6.3 前端类型检查：`pnpm typecheck`（验收：无类型错误）
- [x] 6.4 端到端验证：清卷重建基础设施 → 启动 gateway/auth/system/blog → `admin123 / Admin123456` 登录成功且角色 admin、全权限通配符；`alice01 / Admin@123` 登录成功；注册弱密码（如 `abc12345` 仅两类字符）被拒绝并提示规则（验收：浏览器实际操作通过）
- [ ] 6.5 按交接文档双提交（主代码 commit + docs commit，不 push），并在 commit message 标注本变更（验收：git log 两条提交记录）