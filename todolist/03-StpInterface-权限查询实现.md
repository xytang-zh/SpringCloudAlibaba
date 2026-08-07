# TASK-03：StpInterface 权限查询实现（Dubbo 调 system 获取角色/权限）

> 状态：待执行（规划文档）
> 前置：基础设施 healthy；Nacos 快照最新（见 `00-总览` 第五节）
> 关联：无（完全独立，可并行）
> OpenSpec change 建议名：`implement-stp-interface-permission`

---

## 一、做什么（目标）

让 Sa-Token 的 `@SaCheckRole("ADMIN")` / `@SaCheckPermission("system:user:create")` 对**非超管用户**真正生效：

1. `spring-cloud-common-dubbo` 新增 `UserRpcService` 契约（`getRoleCodes`/`getPermissionCodes`）。
2. `spring-cloud-system` 实现 `@DubboService` 提供者，从角色/权限数据源查询。
3. `spring-cloud-common-satoken` 的 `StpInterfaceImpl` 通过 `@DubboReference` 调用 system 服务，结果缓存到 Redis（TTL 30min ± 10%）。
4. 验证：普通用户（USER）调用 `@SaCheckRole("ADMIN")` 接口返回 403；超管放行。

## 二、为什么（背景与动机）

### 现状问题

| 问题 | 说明 |
|------|------|
| 越权漏洞 | `StpInterfaceImpl`（`common-satoken`）对非超管 `getRoleList/getPermissionList` 返回 `Collections.emptyList()`（`TODO T029`）。管理接口只有 `@SaCheckLogin` 兜底，**普通用户直接调管理接口返回 200**，违反 RBAC 安全红线 |
| 权限点无来源 | common-dubbo 只有 `ArticleRpcService`/`CommentRpcService`，无 `UserRpcService`；system 服务无任何 `@DubboService` 提供者 |
| 文档已承诺 | `spring-cloud-common-satoken/CLAUDE.md` §6.2 明确"数据来源：通过 Dubbo 调用 spring-cloud-system 的 UserRpcService（计划，未实现）" |

### 目标状态

```
@SaCheckRole("ADMIN") / @SaCheckPermission("xxx")
   └── StpInterfaceImpl（common-satoken）
         ├── Redis 缓存命中？─→ 返回
         └── @DubboReference UserRpcService ─→ system:UserRpcServiceImpl
                 ├── getRoleCodes(userId)      → sys_user_role JOIN sys_role
                 └── getPermissionCodes(userId) → 角色→权限映射
```

## 三、怎么做（实施步骤）

### 步骤 0：前置确认

1. 读 `spring-cloud-system` 的 V1.0.0 迁移脚本与实体，确认角色/权限表结构：`sys_user`、`sys_role`、`sys_user_role`、`sys_role_permission`（或 `sys_permission`）实际字段与角色码枚举（USER/AUTHOR/ADMIN）。
2. 确认 `sys_user.role_code` 冗余字段是否存在（若角色是单值字段则查询更简单）。
3. 确认 Dubbo 契约风格：读 `spring-cloud-common-dubbo` 现有 `ArticleRpcService`/`CommentRpcService`，对齐 RPC 接口 + DTO 写法、`@DubboService`/`@DubboReference` 使用（Dubbo 3.3.6 字段注入惯例，非 `@Autowired`）。
4. 确认 Nacos 中 system 服务的 Dubbo 配置（`03-nacos-config.sql` 中 system 服务级配置是否含 `dubbo.*`；记忆里 article/comment 有，system 若缺失需补）。

### 步骤 1：common-dubbo 新增契约

新建 `spring-cloud-common-dubbo/src/main/java/com/xytang/common/dubbo/UserRpcService.java`：

```java
/**
 * 用户权限 RPC 契约（供各业务服务 StpInterface Dubbo 调用 system 获取角色/权限）。
 */
public interface UserRpcService {
    /** 查询用户角色编码列表（如 super_admin / ADMIN / AUTHOR / USER） */
    List<String> getRoleCodes(Long userId);

    /** 查询用户权限点列表（如 system:user:create） */
    List<String> getPermissionCodes(Long userId);
}
```

- 返回 `List<String>` 即可，无需单独 DTO（保持契约最小）。
- 超管特殊处理可放 system 实现内（`userId == CommonConstants.SUPER_ADMIN_ID` 返回通配）。

### 步骤 2：system 服务实现提供者

新建 `spring-cloud-system/.../rpc/UserRpcServiceImpl.java`：

```java
@DubboService
public class UserRpcServiceImpl implements UserRpcService {
    // 注入 UserMapper / RoleMapper / PermissionMapper
    @Override
    public List<String> getRoleCodes(Long userId) {
        // 超管：返回 super_admin（或由调用方 StpInterface 兜底，二选一，避免重复）
        // 普通用户：查 sys_user_role JOIN sys_role 取 role_code
    }
    @Override
    public List<String> getPermissionCodes(Long userId) {
        // 对齐系统权限模型：角色→权限多对多，或角色码→权限点硬编码映射表
        // 若权限表缺失，可先用「角色→权限常量映射」实现，后续补表
    }
}
```

- 启动类确认有 `@EnableDubbo`（对齐 article/comment 的启动类）。
- 结果**不**在 system 侧缓存（缓存由调用方 StpInterface 统一做，避免多端缓存不一致）。

### 步骤 3：StpInterfaceImpl 改 Dubbo 调用 + Redis 缓存

修改 `spring-cloud-common-satoken/src/main/java/com/xytang/common/satoken/stp/StpInterfaceImpl.java`：

```java
@Component
public class StpInterfaceImpl implements StpInterface {
    // Dubbo 字段注入（Dubbo 官方惯例，非 @Autowired）
    @DubboReference(check = false, timeout = 3000)
    private UserRpcService userRpcService;

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Long userId = Long.valueOf(String.valueOf(loginId));
        // 超管快捷返回（保留现有逻辑）
        if (isSuperAdmin(userId)) {
            return List.of(CommonConstants.SUPER_ADMIN_ROLE_CODE);
        }
        // Redis 缓存：spring-cloud:auth:user:roles:{userId}，TTL 1800s ± 10% 随机
        // 缓存未命中 → userRpcService.getRoleCodes(userId) → 写缓存
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        // 同上，key: spring-cloud:auth:user:perms:{userId}
    }
}
```

- 缓存 Key/TTL 对齐 `spring-cloud-alibaba/CLAUDE.md` §11.6 与 `data-model.md` §6（TTL 30min ± 10%）。
- `@DubboReference(check = false)`：system 服务未启动时 StpInterface 调用不阻塞本服务启动（对齐 `dubbo.consumer.check=false` 惯例）。
- 缓存失效策略：用户角色变更时（system 服务改角色接口）需主动删缓存 Key（本任务可提供 `@DubboService UserRpcService` 外的清理方法，或简单依赖 TTL）。
- ⚠️ 依赖：`spring-cloud-common-satoken` pom 需加 `spring-cloud-common-dubbo` 依赖（当前 satoken 只依赖 core，需确认依赖方向不产生循环——common-dubbo 只依赖 core，无循环）。

### 步骤 4：验证与回退

```bash
# 1. 重启 system + 任一业务服务（article 或 comment）
# 2. 用普通用户登录（如 bobuser，密码 Admin@123，用户名 6-18 位）
# 3. 调用管理接口（如文章审核 pending/audit，@SaCheckRole("ADMIN")）→ 期望 403
# 4. 用超管 superadmin 调用同一接口 → 期望 200
# 5. Redis：登录后 keys 'spring-cloud:auth:user:roles:*' 有缓存
```

- 若某管理接口**没有** `@SaCheckRole/@SaCheckPermission` 注解（只 `@SaCheckLogin`），需在调试中定位并补注解——**这是本任务要修的越权面**，逐个管理端点核对。

## 四、验收标准

1. `UserRpcService` 契约 + `UserRpcServiceImpl` 提供者存在，system 服务 Dubbo 注册成功（Nacos 服务列表可见）。
2. 普通用户（USER）访问 `@SaCheckRole("ADMIN")` 管理接口返回 HTTP 403（业务码 2xxx）。
3. 超管（superadmin）访问同一接口正常放行。
4. 角色/权限结果写入 Redis，TTL ≈ 30min；system 未启动时调用方服务仍可启动（`check=false`）。
5. `mvn clean install -DskipTests` 通过，checkstyle 通过。

## 五、风险与回滚

| 风险 | 说明 | 应对 |
|------|------|------|
| satoken 依赖 dubbo 产生循环 | common-satoken → common-dubbo → core，均无反向依赖，无循环 | 确认 common-dubbo 只依赖 core |
| system 未启动影响业务服务权限查询 | StpInterface 调用超时 | `@DubboReference(check=false)` + 超时兜底（失败返回空列表 + WARN 日志，不阻断登录） |
| 权限点数据来源缺失 | 若 `sys_role_permission`/`sys_permission` 表不存在 | 先用角色→权限常量映射（`RoleEnum` 到权限集合），SQL 注释标明"后续补表" |
| 缓存脏数据 | 用户角色变更后权限未更新 | 角色变更接口主动删缓存 Key（本任务提供清理点），或依赖 TTL 兜底 |
| Dubbo QoS 端口冲突 | 多服务同机 22222 冲突 | 已知良性 WARN，不影响；可配 `dubbo.qos.port` 规避 |

**回滚**：`StpInterfaceImpl` 恢复空列表 + 超管分支（即当前代码），删除 `UserRpcService` 契约与实现即可回到现状。

## 六、涉及文件清单

```
spring-cloud-common-dubbo/src/main/java/com/xytang/common/dubbo/UserRpcService.java   （新增）
spring-cloud-system/src/main/java/com/xytang/system/rpc/UserRpcServiceImpl.java        （新增 @DubboService）
spring-cloud-system/src/main/resources/ 启动类需 @EnableDubbo                         （确认/补齐）
spring-cloud-common-satoken/pom.xml                                                   （+ spring-cloud-common-dubbo）
spring-cloud-common-satoken/src/main/java/.../stp/StpInterfaceImpl.java               （改 Dubbo 调用 + Redis 缓存）
spring-cloud-common-satoken/src/.../satoken/ 缓存 Key 常量（如无则补）                （可选）
Nacos 快照 03-nacos-config.sql                                                        （system 补 dubbo.* 若缺失）
各管理端点 Controller                                                    （逐个核对补 @SaCheckRole/@SaCheckPermission）
```

## 七、OpenSpec change 建议

- 能力：`user-auth` 或新增 `stp-permission`；修改 `blog-domain`（RBAC 权限点）。
- spec 要点：`UserRpcService` 契约方法签名、system 提供者查询逻辑、StpInterface 缓存策略（Key/TTL/失效）、各管理端点 `@SaCheckRole` 覆盖清单、越权防护验收（403）。
- 验收以"四、验收标准"为准。