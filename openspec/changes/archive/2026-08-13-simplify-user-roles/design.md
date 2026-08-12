## Context

现状（参见 proposal.md - Why）：
- 三角色模型：`super_admin`(id=1, 999) / `admin`(id=2, 99) / `user`(id=3, 10)，等级继承（高等级自动包含低等级）
- 双管理员账号并存：root(9001, super_admin) + admin(1, admin)，`SuperAdminBootstrapInitializer.resetSuperAdmin()` 兜底 root/Abcd1234
- 密码规则不统一：前端 4 类字符全含 + 8-32 位；后端仅 @Size(8,32) 或"字母+数字"
- 建表/种子由 docker-initdb 统一管理（`script/sql/mysql/04/07`），无 Flyway；跨端契约见仓库根 CLAUDE.md

## Goals / Non-Goals

**Goals:**
- 角色收敛为 admin/user 双角色，admin 全量继承原 super_admin 语义（role_menu 并入 + `*:*:*` 通配符）
- 管理员账号收敛为唯一 `admin123`（昵称「管理员」，密码明文 `Admin123456`），SQL 种子与启动兜底双通道一致
- 密码规则全链路统一：8-20 位 + 大小写字母/数字/特殊符号至少 3 种
- 清理全部 `super_admin` 残留引用（常量/通配符/前端枚举/测试）

**Non-Goals:**
- 不改 user 角色权限点、菜单树结构、页面组件
- 不迁移历史存量数据（学习环境清卷重建即生效；已初始化环境手动重放 SQL 收敛）
- 不引入自定义校验注解/正则库（沿用 @Pattern + 前端 validator）

## Decisions

### 1. 通配符权限从 super_admin 转移到 admin

`CommonConstants`：删除 `SUPER_ADMIN_ROLE_CODE` / `SUPER_ADMIN_ROLE_ID` / `PERMISSION_LEVEL_SUPER_ADMIN`；`SUPER_ADMIN_PERMS` 常量值 `*:*:*` 保留并改名为 `ADMIN_PERMS`。`StpInterfaceImpl.getPermissionList` 中 `roles.contains(SUPER_ADMIN_ROLE_CODE)` 改为 `roles.contains(ADMIN_ROLE_CODE)`；`RbacContext.isSuperAdmin()` 改为 `isAdmin()`（role 含 `admin`）。admin 的通配符结果直接返回、不写 Redis 缓存（原 super_admin 行为一致）。

> 替代方案：admin 走 role_menu 明细权限（不设通配符）——被否：原 super_admin 的菜单分配已并入 admin，且 admin 需保留 `*:*:*` 才能覆盖历史 `@SaCheckRole("super_admin")` 语义与全部按钮权限，通配符转移是语义最贴近的收敛方式。

### 2. 最后一个管理员保护：LastAdminException

`guardLastSuperAdmin` 改为 `guardLastAdmin`，判定条件从 `SUPER_ADMIN_ROLE_ID(1)` 改为 `ADMIN_ROLE_ID(2)`；`LastSuperAdminException` 改名为 `LastAdminException`（同包 `com.xytang.common.core.exception`），`update`/`delete`/`changeStatus` 三处调用同步替换。语义：禁止禁用/删除最后一个 admin 角色用户。

### 3. SQL 脚本收敛（04 / 07）

`04-sca-system-tables.sql`：
- 管理员账号：`system_user` id=1 行改为 `admin123` / 「管理员」/ `Admin123456` 的 Argon2id 哈希（实现时用 PasswordEncoder 生成一次写死，盐固定）；删除 root(9001) 行
- 角色：删除 `super_admin` 行；admin 行 remark 更新（「平台最高权限角色」语义）
- role_menu：原 `role_id=1` 的全部绑定并入 `role_id=2`（admin 获得全量菜单），删除 `role_id=1` 行
- 幂等收敛语句：`DELETE FROM system_role WHERE id=1`、`DELETE FROM system_user WHERE id=9001`、`DELETE FROM system_role_menu WHERE role_id=1`（已初始化环境重放可收敛）
- 注释同步：三角色 → 双角色

`07-sca-seed.sql`：`UPDATE system_user ... WHERE id=1` 的密码哈希改为 `Admin123456`、昵称改为「管理员」；保留 alice01/bobuser/caroluser 三个 user 种子。

> 说明：SQL 中哈希写死 + `resetAdmin()` 启动兜底幂等覆盖，双保险保证 `admin123 / Admin123456` 可登录（auth 服务与 system 服务共用同一张表）。

### 4. 密码规则：8-20 位 + 至少 3 种字符

规则定义：长度 8-20；字符类型四类 = 小写字母 `[a-z]`、大写字母 `[A-Z]`、数字 `\d`、特殊符号（非字母数字的可见字符 `[^A-Za-z0-9]`）；密码内容仅允许可见字符（不含空白）。

正则（前后端同一语义，Java `\\S` / JS `\S`）：
```
^(?:(?=.*[a-z])(?=.*[A-Z])(?=.*\d)|(?=.*[a-z])(?=.*[A-Z])(?=.*[^A-Za-z0-9])|(?=.*[a-z])(?=.*\d)(?=.*[^A-Za-z0-9])|(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]))\S{8,20}$
```
（四类中任选三类的四种三组合 lookahead 并集 = "至少三类"；注意不可用两两组合并集，那等价于"至少两类"）

落地范围：
- 前端 `Login.vue`：登录/注册表单 `PASSWORD_PATTERN` + message 更新
- 前端 `home/Password.vue`：新密码校验（改 validator 逻辑）
- 前端 `system/UserList.vue`：管理员重置密码输入校验
- 后端 `RegisterDTO.password`：`@Size(8,20)` + `@Pattern`（上述正则），message 指明规则
- 后端 `PasswordUpdateDTO.newPassword`：同上
- 后端 `LoginDTO.password`：仅 `@Size(8,20)` 对齐（登录不对存量密码做强字符校验，避免弱历史密码账号无法登录）
- 后端 system 侧 `UserCreateDTO`/`UserUpdateDTO` 密码字段：同 RegisterDTO 规则

> 替代方案：Character 四类计数代码校验（不走正则）——更可读但需在前后端各写一份逻辑；正则一份字符串可两端复用，选中。

### 5. AdminBootstrapInitializer + resetAdmin()

类 `SuperAdminBootstrapInitializer` → `AdminBootstrapInitializer`（`@Order(1)` ApplicationRunner 不变），`run()` 调 `userService.resetAdmin()`；`UserServiceImpl.resetAdmin()` 收敛字段：username=`admin123`、nickname=「管理员」、password=`Admin123456` 的 Argon2id 哈希、roleId=`ADMIN_ROLE_ID(2)`、status=NORMAL、failCount=0、lockUntil=null、deleted=0；清除 Redis `LOGIN_LOCK_PREFIX/PREFIX` + `admin123` 的锁定/失败 Key；控制台输出授权例外日志 `[Admin] 已重置管理员凭据 -> 账号: admin123 | 明文密码: Admin123456`。

### 6. 前端角色枚举与类型清理

`packages/types` 的 `system.ts` / `auth.ts` 删除 `SUPER_ADMIN` 角色枚举项；`UserList.vue` 角色下拉/表格标签删除「超级管理员」选项；`CommentPanel.vue` 等组件中 `super_admin` 角色判断改为 `admin`（grep 全量清理）。

## Risks / Trade-offs

- [已初始化环境不重建库则 super_admin/root 残留] → 04 脚本内加幂等 DELETE 收敛语句；script/CLAUDE.md 记录重放方式
- [密码长度上限 32→20 收紧，极端长密码存量用户登录被前端拦截] → 本项目种子密码均为 8 位合规；后端 LoginDTO 仅长度对齐，无实际存量风险
- [`@SaCheckRole("super_admin")` 历史注解残留] → tasks 中 grep `super_admin` 全库清理，含 gateway/auth/blog 模块
- [Admin123456 哈希写死 SQL，盐值固定] → resetAdmin() 启动兜底会重新 encode 覆盖，哈希仅作 docker init 首启兜底，安全性可接受（学习环境）

## Migration Plan

1. 改 SQL 脚本 → 清卷重建（`docker compose down -v && up -d`）或手动重放 04/07
2. 后端代码与前端代码同步修改 → 重启 system/auth 服务，观察 `[Admin] 已重置管理员凭据` 日志
3. 验证：`admin123 / Admin123456` 登录成功且角色为 admin、权限通配符；alice01 等 user 登录正常；密码规则前后端提示一致
4. 回滚：git revert 变更 commit + 重建库（SQL 收敛为幂等，回滚需恢复旧脚本）

## Open Questions

无（已与用户确认：admin 全量继承、保留 3 个 user 种子、类名一并改名、保护最后一个 admin）。