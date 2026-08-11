# Design: system 服务启动时兜底重置超级管理员（root）

## Context

- 动机见 `proposal.md`：`04-sca-system-tables.sql` 已预置 `root`（id=9001, role_id=1, status=NORMAL）种子，但 SQL 仅 docker-initdb 首次执行；已初始化环境无代码兜底，root 凭据可能被误改/锁定/逻辑删除。
- 约束：
  - `UserServiceImpl` 已注入 `PasswordEncoder`（common-web 的 Argon2id Bean）与 `StringRedisTemplate`，且已实现按用户名查询 `loadUserByUsername` 与清理 auth 风控 Key 的先例（`unlock()` 删除 `auth:login:lock:{u}` / `auth:login:fail:{u}`，前缀与 `spring-cloud-auth` `AuthConstants` 对齐）。
  - `User` 实体为单角色（`roleId` 引用 `system_role.id`），`CommonConstants.SUPER_ADMIN_ROLE_ID = 1L`（`super_admin`）。
  - 需求明确要求：`saveOrUpdate` 语义 + 独立方法 `resetSuperAdmin()` + 控制台输出账号与明文密码。

## Goals / Non-Goals

**Goals:**
- 每次启动后 root 账号确定收敛为：密码 `Abcd1234`（Argon2id）、状态 `NORMAL`、角色 `super_admin`、未逻辑删除、失败计数清零/锁定截止置空。
- Redis 侧 `auth:login:lock:root` / `auth:login:fail:root` 一并清除，保证前后端登录链路不被风控拦截。
- 复用现有 `UserService`/`PasswordEncoder`/`StringRedisTemplate`，不新增依赖、不改 SQL、不改前端。

**Non-Goals:**
- 不处理 Sa-Token 活跃会话（kickout）："账号状态设为正常"限定为 MySQL 状态 + Redis 风控标记，不强制下线旧会话。
- 不处理除 `root` 外的账号；不为本逻辑增加开关配置；不修改初始化 SQL。

## Decisions

### 决策 1：`resetSuperAdmin()` 归属 `UserServiceImpl`，独立 `ApplicationRunner` 触发

- `UserService` 接口新增 `void resetSuperAdmin();`，实现放 `UserServiceImpl`（复用 `saveOrUpdate` 内置能力、`passwordEncoder`、`stringRedisTemplate`）。
- 新增 `com.xytang.system.initializer.SuperAdminBootstrapInitializer implements ApplicationRunner`（`@Order(1)`，与 blog 侧 ES 初始化风格一致），仅注入 `UserService` 并调用 `resetSuperAdmin()`。

```
Spring 容器就绪
      │
      ▼
SuperAdminBootstrapInitializer (ApplicationRunner, @Order(1))
      │ userService.resetSuperAdmin()
      ▼
UserServiceImpl.resetSuperAdmin()
      ├─ loadUserByUsername("root")  ── 存在?（仅映射，不暴露）
      │      ├─ 是：复用 id，set 密码/状态/角色/失败计数/锁定/删除标记
      │      └─ 否：new User（id 交 ASSIGN_ID 生成，补 nickname/email 等）
      ├─ saveOrUpdate(user)                 // MyBatis-Plus 按主键判 insert/update
      ├─ redis delete auth:login:lock:root / auth:login:fail:root
      └─ log.info("超级管理员凭据 -> 账号: root | 明文密码: Abcd1234")
```

- 替代方案 A：独立 `SuperAdminInitializer` 直接注入 `UserMapper`/`PasswordEncoder`/`StringRedisTemplate` 并自行实现存在性分支。否决理由：重复实现 `saveOrUpdate` 语义与字段收敛，且与 `UserServiceImpl` 现有 `loadUserByUsername`/Redis 清理先例重复，违背 DRY。
- 替代方案 B：把启动逻辑全部塞进 `SpringCloudSystemApplication.main`。否决理由：不可测、不可复用，且与 Spring Boot 生命周期组件模型相悖。

### 决策 2：字段收敛与保存策略

- 存在时：`setPassword(encode("Abcd1234"))`、`setStatus(UserStatus.NORMAL)`、`setRoleId(SUPER_ADMIN_ROLE_ID)`、`setFailCount(0)`、`setLockUntil(null)`、`setDeleted(0)`，再 `saveOrUpdate`（走 updateById，`update_time` 由自动填充更新）。
- 不存在时：`new User()`，`setUsername("root")`、nickname=`超级管理员`、email=`root@example.com`，其余同上，`saveOrUpdate`（ASSIGN_ID 生成 id，`create_time`/`creator` 自动填充）。
- 唯一索引（`uk_username`）兜底并发重复插入；单实例学习环境不作为主要关注点。
- **`lockUntil` 置空需 `updateStrategy = ALWAYS`**：MyBatis-Plus `updateById` 默认对 null 字段不生成 SET（`FieldStrategy.NOT_NULL`），`setLockUntil(null)` 会被静默忽略。运行验证证实该问题（篡改后重启 `lock_until` 仍残留旧值），故在 `User.lockUntil` 加 `@TableField(updateStrategy = FieldStrategy.ALWAYS)`，使本方法及既有 `unlock()`/`resetPassword()` 的置空语义真正生效；其余 update 方法均从 DB 读出实体再改部分字段，`lockUntil` 保留原值写回，无副作用。

### 决策 3：Redis 侧仅清風控 Key，不踢下线

- 删除 `auth:login:lock:root` 与 `auth:login:fail:root`（与 `unlock()` 一致，前缀对齐 auth `AuthConstants`）。
- 不调用 `StpUtil.kickout`：需求聚焦"账号状态"而非会话生命周期；root 通常无活跃会话，避免引入无关副作用。

### 决策 4：控制台明文密码属授权例外

- 用 `log.info` 输出，格式 `[SuperAdmin] 已重置超级管理员，账号: root，明文密码: Abcd1234`。
- 代码注释明确标注：学习向项目，用户（所有者）明确要求输出明文密码；此为该场景的授权例外，违反默认"日志禁打密码"红线，仅限此启动初始化方法。

## Risks / Trade-offs

- [每次启动强制重置 root 密码，手动改动被覆盖] → 学习向确定性行为，符合需求"更新其密码为 Abcd1234"；如未来需要可加开关配置（本期 Non-Goal）。
- [明文密码入日志，违反默认安全红线] → 明确授权例外 + 注释说明 + 仅启动输出一次；生产环境需移除（本期为学习项目）。
- [多实例并发启动可能同时插入 root] → `username` 唯一索引兜底，失败即反映配置问题；单实例学习环境风险可忽略。
- [DB/Redis 启动时不可用导致 Runner 抛异常、服务启动失败] → 不 try-catch 吞异常，让启动失败显式暴露（学习场景下依赖就绪是硬前提）；与 blog 侧 ES Initializer 行为一致。

## Migration Plan

- 无数据迁移：纯代码变更，新增 `SuperAdminBootstrapInitializer` 与 `UserService.resetSuperAdmin()`。
- 回滚：删除上述两个类/方法即可，不影响既有用户 CRUD 与登录链路。
- 验证：启动 `spring-cloud-system` 后观察控制台凭据日志；用 `root / Abcd1234` 经网关登录成功；手动改密码/状态/Redis 风控 Key 后重启服务，登录恢复。

## Open Questions

无（需求与实现路径均已明确）。