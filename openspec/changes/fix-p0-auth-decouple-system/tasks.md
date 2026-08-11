## 1. 探查阶段（代码审计）

> 关联 spec：[spec.md § C-P0-01](file:///d:/WorkSpace/Projects\sca-fullstack-lab\openspec\specs\project-audit-issues\spec.md#c-p0-01)

### 任务 1.1 定位所有直连 System 库的调用点
- [ ] 1.1.1 `grep -r "com.xytang.system.mapper"` spring-cloud-auth 目录：检查 Mapper 是否直接 import system 包
- [ ] 1.1.2 `grep -r "system_" spring-cloud-auth/src/main`（含 java + xml）：检查所有 SQL 中 system_user/system_role/system_permission 等表
- [ ] 1.1.3 检查 auth pom.xml 是否依赖 spring-cloud-system：`<artifactId>spring-cloud-system</artifactId>`
- [ ] 1.1.4 检查 AuthServiceImpl / StpInterfaceImpl：列清所有调用 authUserMapper 查角色/权限的方法（至少 register/login 两处，若有 getRoleList/getPermissionList 也记录）
- [ ] 1.1.5 检查 Menu/Permission 相关查询（若有跨库 JOIN 一并记录）
- [ ] 1.1.6 输出「调用点迁移清单」到临时文件（最后交付物复用）

---

## 2. 接口扩展（common-dubbo + system Provider）

### 任务 2.1 UserRpcService 加默认方法（非破坏性）
- [ ] 2.1.1 定位 `spring-cloud-common-dubbo` 下 `UserRpcService.java` 路径
- [ ] 2.1.2 新增 `Result<List<String>> getRoleCodesByUserId(Long userId)` 默认方法：`return R.ok(List.of())`，加 `@SuppressWarnings("unused")`
- [ ] 2.1.3 新增 `Result<Long> getDefaultUserRoleId()` 默认方法：`return R.ok(null)`，加 `@SuppressWarnings("unused")`
- [ ] 2.1.4 编译门禁：`mvn -pl spring-cloud-common/spring-cloud-common-dubbo -am compile -DskipTests` exit 0

### 任务 2.2 System Provider 侧实现真实逻辑
- [ ] 2.2.1 定位 system 服务 `UserRpcServiceImpl.java`
- [ ] 2.2.2 确认 `@DubboService(version = "1.0.0")` 注解存在（若缺则加）
- [ ] 2.2.3 实现 `getRoleCodesByUserId(Long userId)`：迁移原 AuthUserMapper.selectRoleCodesByUserId 的 SQL（跨库 JOIN system_user + system_role → 现在同库内 JOIN）
- [ ] 2.2.4 实现 `getDefaultUserRoleId()`：迁移原 AuthUserMapper.selectUserRoleId SQL（查 system_role 表 roleCode='ROLE_USER' 或默认角色对应的 ID）
- [ ] 2.2.5 编译门禁：`mvn -pl spring-cloud-services/spring-cloud-system -am compile -DskipTests` exit 0

---

## 3. Auth 服务改造（核心解耦）

### 任务 3.1 删除跨库 SQL（Mapper 层）
- [ ] 3.1.1 删除 AuthUserMapper.java 中 `selectRoleCodesByUserId` 方法签名
- [ ] 3.1.2 删除 AuthUserMapper.java 中 `selectUserRoleId` 方法签名
- [ ] 3.1.3 删除 AuthUserMapper.xml（或对应注解 SQL）中两条 statement
- [ ] 3.1.4 若有其他跨库 SQL（任务 1.1.5 发现的），一并删除

### 任务 3.2 POM 清理依赖
- [ ] 3.2.1 编辑 spring-cloud-auth/pom.xml：删除所有 `<artifactId>spring-cloud-system</artifactId>` 依赖（若存在）
- [ ] 3.2.2 确认仅保留 `spring-cloud-common-dubbo` + `spring-cloud-common-sa-token` 等公共模块依赖
- [ ] 3.2.3 `mvn dependency:tree -pl spring-cloud-auth` 验证无 spring-cloud-system 传递依赖

### 任务 3.3 AuthServiceImpl 改造（构造器注入，0 @Autowired）
- [ ] 3.3.1 类字段加：
  ```java
  @DubboReference(version = "1.0.0", check = false, timeout = 3000, retries = 0)
  private final UserRpcService userRpcService;
  ```
  （**注意**：@DubboReference 是字段注解；构造器注入只用于 Spring Bean，Dubbo Reference 走字段注入属规范例外，但其他普通 Bean 仍必须构造器注入）
- [ ] 3.3.2 新增 Caffeine 本地缓存字段：`Cache<Long, Long> defaultUserRoleIdCache`（TTL 1h，maxSize=1）
- [ ] 3.3.3 新增私有方法 `getDefaultUserRoleIdWithCache()`：按 Design D4 实现（缓存未命中 → RPC，失败抛 BizException）
- [ ] 3.3.4 `register()` 方法改造：
  - 原 `authUserMapper.selectUserRoleId()` → 调 `getDefaultUserRoleIdWithCache()`
  - 外围包 `try-catch RpcException`（或由 getDefaultUserRoleIdWithCache 内部抛 BizException），确保事务回滚
  - 禁止 catch RuntimeException 或 Exception
- [ ] 3.3.5 `login()` 方法改造（若 login 内部查角色）：
  - 原 `authUserMapper.selectRoleCodesByUserId(userId)` → 调 `userRpcService.getRoleCodesByUserId(userId)`
  - try-catch `RpcException`：失败返回 `List.of()`，记 WARN 日志，登录继续

### 任务 3.4 StpInterfaceImpl 改造（若有）
- [ ] 3.4.1 定位 `StpInterfaceImpl.getRoleList()` / `getPermissionList()`（若它直连 AuthUserMapper 或 System Mapper）
- [ ] 3.4.2 改为 Dubbo 调用 + RpcException 兜底降级空列表
- [ ] 3.4.3 确保 `@DubboReference(version="1.0.0", check=false, timeout=3000)`

### 任务 3.5 其他调用点（任务 1.1 发现的）
- [ ] 3.5.1 Menu/Permission 查询若有跨库 JOIN → 同理拆 Dubbo 调用（需对应扩展 UserRpcService 加方法，按任务 2.1/2.2 模板）

---

## 4. 质量门禁

### 任务 4.1 编译 + Checkstyle（0 红线）
- [ ] 4.1.1 全量编译：`mvn -pl spring-cloud-services/spring-cloud-auth -am compile -DskipTests` exit 0
- [ ] 4.1.2 Checkstyle：`mvn -pl spring-cloud-services/spring-cloud-auth -am checkstyle:check -q` exit 0，0 violations
- [ ] 4.1.3 红线自验：
  - `grep -r "@Autowired" spring-cloud-auth/src/main/java` → 0 匹配（@DubboReference 不算）
  - `grep -rn "throw new RuntimeException" spring-cloud-auth/src/main/java` → 0 匹配
  - `grep -rn "catch (Exception" spring-cloud-auth/src/main/java` → 0 匹配（允许 catch RpcException / BizException）

### 任务 4.2 单元测试修复（若存在）
- [ ] 4.2.1 若有 AuthServiceImplTest 或类似：`@MockBean UserRpcService` 注入，避免 NoSuchBean
- [ ] 4.2.2 Mock 返回值：register 场景 mock `getDefaultUserRoleId()` 返回固定值；login 场景 mock `getRoleCodesByUserId()` 返回 `List.of("ROLE_USER")`
- [ ] 4.2.3 运行测试：`mvn -pl spring-cloud-auth test -DfailIfNoTests=false` exit 0

---

## 5. 收尾 & 回写 checklist

### 任务 5.1 Git 规范双提交
- [ ] 5.1.1 主代码 commit（不包含 checklist 变更）：
  ```
  feat(backend): [C-P0-01] Auth 去直连 System 库，专库专用闭环 + Dubbo version=1.0.0
  Body:
  - [C-P0-01] common-dubbo UserRpcService 加 getRoleCodesByUserId/getDefaultUserRoleId 默认方法空实现
  - [C-P0-01] system UserRpcServiceImpl(version=1.0.0) 迁移原跨库 SQL 实现真实逻辑
  - [C-P0-01] auth AuthUserMapper 删除 selectRoleCodesByUserId/selectUserRoleId 两条跨库 SQL
  - [C-P0-01] auth AuthServiceImpl.register: Dubbo + Caffeine 1h 缓存默认角色ID；RPC失败抛BizException事务回滚
  - [C-P0-01] auth AuthServiceImpl.login/StpInterfaceImpl: Dubbo查角色；RpcException降级空角色登录不中断
  - [C-P0-01] auth pom 删除 spring-cloud-system 依赖；Auth仅依赖 common-dubbo + common-sa-token
  - [C-P0-03] 所有 @DubboReference 套兜底模板(version=1.0.0,check=false,timeout=3000) + catch RpcException
  See openspec/specs/project-audit-issues/spec.md#c-p0-01
  Change-Id: fix-p0-auth-decouple-system
  ```
- [ ] 5.1.2 回写 issues-checklist.md C-P0-01 行：
  - 状态 → ✅ 已修复待验
  - 实际工时 → 填 ~2d 真实值
  - 认领人 → Trae
  - Commit → 填 5.1.1 的真实 hash（7 位短 hash 即可）
  - Change → fix-p0-auth-decouple-system
- [ ] 5.1.3 checklist 回写单独 docs commit：
  ```
  docs(checklist): [C-P0-01] 回写修复状态，关联 commit <hash>
  Body:
  - C-P0-01 状态 ✅ 已修复待验，实际工时 ~2d，认领人 Trae
  - 关联 Change fix-p0-auth-decouple-system，主代码 commit <hash>
  ```

### 任务 5.2 最终交付物输出
- [ ] 5.2.1 输出 commit hash pair（主代码 commit + docs commit）
- [ ] 5.2.2 输出失败项列表（若任务 4.1/4.2 有未通过项）
- [ ] 5.2.3 输出调用点迁移清单（对应任务 1.1.6 的结果）
