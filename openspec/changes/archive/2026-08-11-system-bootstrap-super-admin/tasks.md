## 1. UserService 增加 resetSuperAdmin()

- [x] 1.1 在 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/service/UserService.java` 接口新增 `void resetSuperAdmin();` 声明（Javadoc 说明：启动时兜底收敛 root 超级管理员账号）
- [x] 1.2 在 `UserServiceImpl.java` 实现 `resetSuperAdmin()`：
  - 用 `loadUserByUsername("root")` 查询；存在则复用 id，不存在则 `new User()` 并补 username=nickname=`超级管理员`、email=`root@example.com`
  - 收敛字段：`password=passwordEncoder.encode("Abcd1234")`、`status=UserStatus.NORMAL`、`roleId=CommonConstants.SUPER_ADMIN_ROLE_ID`、`failCount=0`、`lockUntil=null`、`deleted=0`
  - 调用 `saveOrUpdate(user)`（MyBatis-Plus 按主键判断 insert/update）
  - 清理 Redis：`stringRedisTemplate.delete("auth:login:lock:root")`、`stringRedisTemplate.delete("auth:login:fail:root")`（前缀对齐 auth `AuthConstants`，可复用 `UserServiceImpl` 已有 `LOGIN_FAIL_PREFIX`/`LOGIN_LOCK_PREFIX` 常量并拼接 `"root"`）
  - `log.info` 输出「超级管理员凭据 -> 账号: root | 明文密码: Abcd1234」，并加注释说明此输出为学习向授权例外（违反默认日志禁密码红线）

## 2. 启动时触发

- [x] 2.1 新增 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/initializer/SuperAdminBootstrapInitializer.java`：`@Component` + `ApplicationRunner`，`@Order(1)`，构造器注入 `UserService`，`run()` 中调用 `userService.resetSuperAdmin()`
- [x] 2.2 确认 `@MapperScan` 与 `scanBasePackages` 已覆盖新包（`com.xytang.system` 已覆盖，无需改动启动类）

## 3. 测试与静态校验

- [x] 3.1 在 `spring-cloud-system/src/test/java/com/xytang/system/service/impl/UserServiceImplTest.java` 补充 `resetSuperAdmin` 用例：root 已存在（走 update）、root 不存在（走 insert）、Redis 锁定/失败 Key 被删除、`saveOrUpdate` 与 `passwordEncoder.encode` 各被调用一次
- [x] 3.2 静态校验：`mvn checkstyle:check -pl spring-cloud-system -am` 通过（无 `@Autowired`/无 System.out/大括号/行宽等违规）
- [x] 3.3 编译校验：`mvn clean compile -pl spring-cloud-system -am -DskipTests` 通过

## 4. 运行验证

- [x] 4.1 启动 `spring-cloud-system`（依赖 Nacos/MySQL/Redis 就绪），观察控制台出现 `账号: root | 明文密码: Abcd1234` 日志
- [x] 4.2 手动篡改 root 密码/状态/Redis 风控 Key 后重启服务，确认 `root / Abcd1234` 经网关登录成功（验证兜底收敛与 Redis 同步）

> 补充：运行验证中发现 `User.lockUntil` 因 MyBatis-Plus update 默认忽略 null 字段而无法置空，已在 `User.java` 加 `@TableField(updateStrategy = FieldStrategy.ALWAYS)` 修复（同时修复 unlock/resetPassword 的同类问题）。