## Context

现状（见 proposal.md Why）：`StpInterfaceImpl`（common-satoken）对非超管返回空列表，`@SaCheckRole`/`@SaCheckPermission` 不生效。本次打通「StpInterface → Dubbo → system 服务」链路并加 Redis 缓存。

已确认的现状约束：

- 表：`sys_user`（无 role_code 冗余字段）、`sys_user_role`（user_id, role_id）、`sys_role`（role_code 唯一）、`sys_menu`（perms）、`sys_role_menu`。**无权限表**，seed 无菜单关联数据 → 权限点走「角色→常量映射」。
- system 服务现状：启动类无 `@EnableDubbo`、POM 无 dubbo 依赖（article/comment 已有 `dubbo-spring-boot-starter` + `spring-cloud-common-dubbo` 样例）、Nacos 服务级配置无 dubbo 段。
- auth 服务扫描 `com.xytang.common`，会一起加载 `StpInterfaceImpl` → 其 Nacos 配置也需 dubbo 段（consumer 侧）。
- 父 POM 已管理 `dubbo-bom 3.3.6`；`CacheKeyConstants.USER_ROLES`/`USER_PERMS` 已存在。
- 角色数据：super_admin(1)/USER(2)/AUTHOR(3)/ADMIN(4)。

## Goals / Non-Goals

**Goals:**

- 非超管用户角色/权限经 Dubbo 从 system 获取，Redis 缓存（TTL 30min ± 10%）。
- `@SaCheckRole("ADMIN")` 对审核类管理端点真正生效（403/放行）。
- 超管（loginId=0）行为不变。

**Non-Goals:**

- 不建权限表/菜单数据；不做角色变更主动清理缓存；不为全部管理端点补注解（见 proposal Non-goals）。

## Decisions

### D1：权限点来源 = 角色→常量映射（system 侧）

`UserRpcServiceImpl` 内定义 `Map<String, Set<String>> ROLE_PERMS`：

```
USER    → {blog:article:read, blog:comment:create}
AUTHOR  → USER + {blog:article:create, blog:article:update:own, blog:article:delete:own}
ADMIN   → AUTHOR + {blog:article:audit, blog:comment:audit, system:user:manage}
```

- **替代方案 A**：`sys_role_menu JOIN sys_menu.perms`——现状无数据，会查空，且引入菜单模型，弃用。
- **替代方案 B**：新增 `sys_permission` 表——超出本任务，留后续。
- 理由：与任务文档一致，最小可靠；常量旁留 SQL 注释"后续补表"。

### D2：角色查询走自定义 SQL JOIN（不新增实体）

system 现有 entity/mapper 无 `UserRole`。在 `RoleMapper` 增加注解 SQL 方法：

```java
@Select("SELECT r.role_code FROM sys_role r "
        + "JOIN sys_user_role ur ON r.id = ur.role_id "
        + "WHERE ur.user_id = #{userId} AND r.deleted = 0")
List<String> selectRoleCodesByUserId(@Param("userId") Long userId);
```

- **替代方案**：新增 `UserRole` 实体 + `UserRoleMapper`——仅为一条 JOIN 查询引入实体，过度设计，弃用。
- fullName 对齐 MyBatis-Plus 逻辑删除（role.deleted=0 自动于 SQL 明确写出）。

### D3：StpInterfaceImpl 改造（Dubbo 引用 + Redis 缓存）

```java
@Component
public class StpInterfaceImpl implements StpInterface {
    /** Dubbo 字段注入（Dubbo 官方惯例，非 @Autowired；check=false 防 system 未起时阻塞启动） */
    @DubboReference(check = false, timeout = 3000)
    private UserRpcService userRpcService;

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Long userId = Long.valueOf(String.valueOf(loginId));
        if (isSuperAdmin(userId)) { // 保持超管快捷返回
            return List.of(CommonConstants.SUPER_ADMIN_ROLE_CODE);
        }
        return getCachedOrRpc(CacheKeyConstants.USER_ROLES + userId,
                () -> userRpcService.getRoleCodes(userId));
    }
    // getPermissionList 同构，Key = USER_PERMS + userId
}
```

- 缓存读写：`StringRedisTemplate` + Jackson 序列化 `List<String>` 为 JSON 数组；TTL = 1800 + `Random(-180, 180)` 秒。
- 兜底：RPC 异常（`check=false` 下仍可能超时/无提供者）→ catch 精确异常，返回空列表 + WARN 日志，不阻断。
- **依赖**：common-satoken POM 增加 `spring-cloud-common-dubbo`（无循环：dubbo 只依赖 core）+ `dubbo-spring-boot-starter`（提供 `@DubboReference`）；Redis 复用 `sa-token-redis-jackson` 传递的 Spring Data Redis（若编译期不可用则显式加 `spring-boot-starter-data-redis`）。

### D4：system 补齐 Dubbo 提供者能力

1. 新增 `com.xytang.system.rpc.UserRpcServiceImpl`：`@DubboService` + `@RequiredArgsConstructor` 构造器注入 `RoleMapper`；对 `userId == CommonConstants.SUPER_ADMIN_ID` 返回 super_admin / `*:*:*`（双保险，StpInterface 已短路超管）。
2. 启动类加 `@EnableDubbo`。
3. POM 增加 `dubbo-spring-boot-starter` + `spring-cloud-common-dubbo`。
4. Nacos 快照 `spring-cloud-system.yaml` 补 dubbo 段：`application.name`、`protocol tri:20882`、`registry/config-center/metadata-report`（Nacos 认证三处参数，对齐 article）。

### D5：auth 补 dubbo consumer 配置

auth 因共享 `StpInterfaceImpl` 需初始化 `@DubboReference`。`spring-cloud-auth.yaml` 补 dubbo 段：`application.name` + `registry/config-center/metadata-report`（Nacos 认证参数）+ `consumer.check=false/timeout=3000`。auth 无 `@DubboService`，不配 protocol 端口。

- **替代方案**：条件注入/懒加载让 auth 跳过 Dubbo 初始化——非 Dubbo 官方惯例，需 hack，弃用。

### D6：核心管理端点补 `@SaCheckRole("ADMIN")`

| 端点 | 位置 |
|------|------|
| 文章审核 `POST /articles/{id}/audit` | `ArticleController` |
| 待审核文章列表 | `ArticleController` |
| 评论审核 | `CommentController` |

- 仅这三处作验收用例，其余管理端点留后续任务。

## Risks / Trade-offs

- **[system 未启动影响业务服务权限查询]** → `@DubboReference(check=false)` + 超时 3000ms + 失败返回空列表 + WARN，不阻断登录。
- **[权限点硬编码映射与未来补表冲突]** → 常量集中定义于 `UserRpcServiceImpl`，后续补表只改实现，RPC 契约不变。
- **[auth 启动依赖 dubbo registry]** → 补 auth Nacos dubbo 段；若 Nacos 不可用 auth 启动报错（与 article/comment 一致，属基础设施就绪前提）。
- **[缓存脏数据]** → 本任务依赖 TTL 30min 兜底；system 未来加角色分配接口时再补主动清理。
- **[Dubbo QoS 端口冲突]** → 已知良性 WARN，不处理。

## Migration Plan

1. 基础设施与 Nacos 快照重放（`docker exec -i sca-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql`）。
2. 编译：`mvn clean install -DskipTests`（checkstyle 绑定 validate）。
3. 启动顺序：system → article/comment（auth 可选）。
4. 验收：bobuser(USER) 调审核接口 → 403；admin(ADMIN) → 200；root(超管) → 200；Redis `keys 'spring-cloud:auth:user:*'` 有缓存。
5. 回滚：`StpInterfaceImpl` 恢复空列表 + 超管分支，删除 `UserRpcService` 契约与 `UserRpcServiceImpl`，撤销 Nacos dubbo 段与端点注解。

## Open Questions

无——所有影响 spec/方案/任务的未知点已在 propose 阶段与用户确认。