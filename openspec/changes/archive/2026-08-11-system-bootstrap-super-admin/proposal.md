# system 服务启动时兜底重置超级管理员（root）

## Why

`04-sca-system-tables.sql` 已预置 `root`（id=9001）超级管理员种子，但 SQL 仅在 docker-initdb 首次初始化时执行一次；已初始化环境下 root 的密码/状态/角色可能被误改、被锁定或逻辑删除，导致学习时无法用 `root / Abcd1234` 登录。需在 `spring-cloud-system` 服务启动时以代码兜底"保存或更新"root 账号，保证学习环境每次启动后超级管理员凭据确定可用，并在控制台打印账号与明文密码便于取用。

## What Changes

- `spring-cloud-system` 启动时（`ApplicationRunner`）自动执行 `resetSuperAdmin()`：按用户名 `root` 查询，存在则更新、不存在则插入（MyBatis-Plus `saveOrUpdate`）。
- 密码统一重置为 `Abcd1234`（经 Argon2id `PasswordEncoder` 加密后落库）。
- 账号状态统一设为正常（`UserStatus.NORMAL`），并同步保证 Redis 侧状态一致：清除 `auth:login:lock:root` / `auth:login:fail:root` 锁定与失败计数标记（对齐 auth 登录风控前缀）。
- 角色统一设为超级管理员：`roleId = CommonConstants.SUPER_ADMIN_ROLE_ID`（1，`super_admin`）。
- 逻辑删除标记归零（`deleted=0`），失败计数清零、锁定截止时间置空，确保全字段可登录。
- 控制台输出账号 `root` 与明文密码 `Abcd1234`（学习向有意为之，走 `log.info`，违反默认"日志禁打密码"红线，需注释说明属授权例外）。

## Capabilities

### New Capabilities
- `super-admin-bootstrap`: 系统管理服务启动时对超级管理员 `root` 的兜底重置规范——账号存在性保证、密码/状态/角色字段收敛、Redis 侧状态同步、控制台凭据输出。

### Modified Capabilities
-（无。本次不改变登录/权限判定等既有行为，仅新增启动兜底逻辑。）

## Impact

- 后端模块：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-system`
  - 新增 `SuperAdminBootstrapInitializer`（`ApplicationRunner`，`@Order` 与 blog 侧 ES 初始化对齐）。
  - `UserService` / `UserServiceImpl` 新增 `resetSuperAdmin()` 方法（复用已有 `PasswordEncoder`、`StringRedisTemplate`、`saveOrUpdate`）。
- 复用现有常量：`CommonConstants.SUPER_ADMIN_ROLE_ID`（=1）、auth 侧 `AuthConstants.LOGIN_LOCK_PREFIX` / `LOGIN_FAIL_PREFIX`（`auth:login:lock:` / `auth:login:fail:`）。
- 无前端影响；不改动 SQL 初始化脚本（root 种子已存在，本变更为代码层兜底）。
- 文档：本变更新增 `super-admin-bootstrap` 规格。

## Non-goals

- 不改变登录/注册/权限判定/会话管理逻辑（认证仍走 auth 服务统一数据库校验）。
- 不做前端任何改动。
- 不修改 `script/sql/*` 初始化脚本（root 种子已预置，本次仅代码兜底）。
- 不处理除 `root` 外的其他账号（admin/alice01 等不受影响）。
- 不为该启动逻辑提供开关配置（固定执行，保持学习向确定行为）。