## Context

1. **当前跨库 SQL 位置**：见 [AuthUserMapper.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-services/spring-cloud-auth/src/main/java/com/xytang/auth/mapper/AuthUserMapper.java)，需 grep 确认 `selectRoleCodesByUserId` 与 `selectUserRoleId` 两条方法签名及对应 XML
2. **Dubbo Reference 注解命名**：项目统一使用 `@org.apache.dubbo.config.annotation.DubboReference`（非 Spring Cloud Alibaba 早期 `@Reference`），`@DubboService` 同理；version="1.0.0" 按 C-P2-03 规范
3. **C-P0-03 合规兜底模板参考**：StpInterfaceImpl 已有 `@DubboReference(check=false, timeout=3000)` + `catch RpcException` 模式，ArticleServiceImpl.notifyArticleAuthor 也有先例，本次修复严格对齐：**只 catch RpcException，不 catch RuntimeException/Exception**
4. **BizCode 业务码体系**：项目 Result 结构 + BizCodeEnum（或类似），注册场景不可用需返回明确业务码（如 BIZ_REGISTER_UNAVAILABLE）；登录场景空角色兜底不返回错误
5. **后端三条红线**：0 @Autowired（必须构造器注入）/ 0 RuntimeException 直接抛出（必须用 BizException + BizCode）/ 0 catch Exception（只 catch 明确业务异常 + RpcException）

## Goals / Non-Goals

**Goals:**
1. **专库专用**：AuthUserMapper 中 0 条 SQL 涉及 system_user、system_role 表；MySQL general log 验证 Auth 数据源只操作 auth 库
2. **功能一致**：修复前后注册默认角色 ID 相同；登录后 Sa-Token 会话角色编码列表完全一致（对比 Redis 会话 Hash）
3. **RPC 兜底**：停掉 System 服务，单独启动 Auth：
   - 登录流程仍 200 成功（降级为空角色，用户能进主页，受限接口 403 可预期）
   - 注册流程返回明确业务码（非 500），事务回滚不写脏数据
4. **0 红线违规**：编译通过后 0 @Autowired / 0 RuntimeException 抛出 / 0 catch Exception

**Non-Goals:**
- 不做默认角色 ID 的 Redis 分布式缓存（仅 Caffeine JVM 本地缓存 1h，后续 XXL-JOB 异步刷新是 P2）
- 不做 UserRpcService 的 mock fallback class（侵入最小，只用 try-catch 模板）
- 不修复 Auth 服务其他非本问题的代码质量问题

## Decisions

### D1 接口扩展策略：默认方法空实现 + @SuppressWarnings（非破坏性）

UserRpcService 加 2 个方法：
```java
@SuppressWarnings("unused")
default Result<List<String>> getRoleCodesByUserId(Long userId) {
    return R.ok(List.of());
}

@SuppressWarnings("unused")
default Result<Long> getDefaultUserRoleId() {
    return R.ok(null);
}
```

**理由**：
- 不破坏现有 4 个实现（common-dubbo 被多个服务依赖，编译期不强制实现）
- System 服务 Provider 侧 override 即可；其他未升级的 Consumer 调用走默认空实现（返回空列表/null，不会 NPE）
- 加 @SuppressWarnings 避免未使用警告

**替代方案否决**：新建子接口 `UserRpcServiceV2` → 否决，过度设计，2 个方法没必要分裂接口

### D2 @DubboReference 配置（强制对齐 C-P2-03 + C-P0-03）

```java
@DubboReference(version = "1.0.0", check = false, timeout = 3000, retries = 0)
private final UserRpcService userRpcService;
```

- **version="1.0.0"**：避免未来不兼容升级时新旧 Provider 混挂
- **check=false**：Auth 启动时不强制检查 System Provider 是否存在（System 宕机时 Auth 仍能启动，符合降级预期）
- **timeout=3000**：3s 超时，对齐现有 StpInterfaceImpl 配置
- **retries=0**：注册/登录都是用户同步等待场景，超时不重试直接降级

### D3 降级策略对照表（严格语义对齐）

| 调用位置 | catch 什么异常 | 降级行为 | 日志级别 |
|----------|----------------|----------|----------|
| AuthServiceImpl.register() → getDefaultUserRoleId | `RpcException` | 抛 `BizException(BIZ_REGISTER_UNAVAILABLE, "系统繁忙，注册暂不可用，请稍后重试")`，事务回滚 | WARN + userId + e |
| AuthServiceImpl.login() → getRoleCodesByUserId | `RpcException` | 返回 `List.of()`（空角色），登录流程继续，会话存空角色 | WARN + loginAccount + e |
| StpInterfaceImpl.getRoleList（若有）→ getRoleCodesByUserId | `RpcException` | 返回 `List.of()`，Sa-Token 鉴权时无角色（安全默认拒绝） | WARN + userId + e |
| 其他 Menu/Permission 查询（若发现） | `RpcException` | 同上对应场景降级 | 同上 |

**关键**：register 场景 RPC 失败必须抛 BizException 触发事务回滚（`@Transactional` 回滚 BizException），绝不写半条 auth_user。

### D4 默认角色 ID 本地缓存：Caffeine 1h TTL

```java
// AuthServiceImpl 字段
private final Cache<Long, Long> defaultUserRoleIdCache = Caffeine.newBuilder()
    .expireAfterWrite(Duration.ofHours(1))
    .maximumSize(1)
    .build();

// 获取逻辑
private Long getDefaultUserRoleIdWithCache() {
    return defaultUserRoleIdCache.get(1L, k -> {
        Result<Long> result = userRpcService.getDefaultUserRoleId();
        if (result == null || !result.isSuccess() || result.getData() == null) {
            throw new BizException(BizCodeEnum.BIZ_REGISTER_UNAVAILABLE);
        }
        return result.getData();
    });
}
```

- **TTL 1h**：默认角色 ID 几乎不变，1h 刷新一次足够
- **maximumSize=1**：只缓存一个值，内存占用可忽略
- **get 语义**：缓存未命中 → 调 RPC；RPC 失败 → 抛 BizException 不缓存（下次请求重试）

## 两拍验收脚本（SHALL 通过命令行可复现）

### 验收 1：专库专用 + 无 System 依赖
```powershell
# 1. Auth 编译依赖不包含 spring-cloud-system
cd d:\WorkSpace\Projects\sca-fullstack-lab ; mvn dependency:tree -pl spring-cloud-alibaba/spring-cloud-services/spring-cloud-auth | Select-String "spring-cloud-system"
# 预期：无任何输出（匹配不到）

# 2. AuthUserMapper 中无 system_ 表关键字
cd d:\WorkSpace\Projects\sca-fullstack-lab ; Select-String -Path "spring-cloud-alibaba\spring-cloud-services\spring-cloud-auth\src\main\java\com\xytang\auth\mapper\AuthUserMapper.java" -Pattern "system_"
cd d:\WorkSpace\Projects\sca-fullstack-lab ; Get-ChildItem -Path "spring-cloud-alibaba\spring-cloud-services\spring-cloud-auth\src\main\resources" -Recurse -Filter "*.xml" | Select-String -Pattern "system_"
# 预期：两条命令都无输出
```

### 验收 2：功能一致（System 服务正常启动）
```powershell
# 1. 注册新用户 → 默认角色 ID 与修复前一致
# 预期：auth_user.role_id = 修复前相同值（通常是 ROLE_USER 对应的 ID）

# 2. 同一用户登录 → 对比 Sa-Token 会话角色编码
# Redis CLI: HGETALL spring-cloud:auth:login:session:{tokenValue}
# 预期：角色编码列表与修复前完全一致（如 ["ROLE_USER"]）
```

### 验收 3：RPC 兜底（仅启动 Auth，停掉 System）
```powershell
# 1. 登录接口
curl -X POST http://localhost:8081/api/auth/login -H "Content-Type: application/json" -d '{"account":"test","password":"123456"}'
# 预期：HTTP 200，R.ok(登录成功)，但角色为空（后续访问 /api/system/** 接口 403）

# 2. 注册接口
curl -X POST http://localhost:8081/api/auth/register -H "Content-Type: application/json" -d '{"account":"newuser","password":"123456","email":"n@n.com"}'
# 预期：HTTP 200，R.code=业务注册不可用码（非 200 非 500），auth_user 表无该新用户记录
```

### 验收 4：红线 0 违规
```powershell
cd d:\WorkSpace\Projects\sca-fullstack-lab
mvn -pl spring-cloud-alibaba/spring-cloud-services/spring-cloud-auth -am compile -DskipTests checkstyle:check -q
# 预期：exit 0，无 ERROR 输出
```
