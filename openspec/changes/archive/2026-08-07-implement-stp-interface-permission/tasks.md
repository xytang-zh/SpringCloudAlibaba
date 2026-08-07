## 1. common-dubbo 契约

- [x] 1.1 新增 `UserRpcService` 接口（`getRoleCodes(Long)` / `getPermissionCodes(Long)`，返回 `List<String>`）。
  - 模块：`spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-dubbo/src/main/java/com/xytang/common/dubbo/UserRpcService.java`
  - 验收：`mvn clean install -DskipTests -pl spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-dubbo -am`

## 2. system Dubbo 提供者

- [x] 2.1 `RoleMapper` 增加 `selectRoleCodesByUserId(Long userId)`（`@Select` 注解 SQL：`sys_role JOIN sys_user_role`）。
  - 模块：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/mapper/RoleMapper.java`
  - 验收：`mvn clean install -DskipTests -pl spring-cloud-alibaba/spring-cloud-services/spring-cloud-system -am`
- [x] 2.2 新增 `UserRpcServiceImpl`（`@DubboService` + `@RequiredArgsConstructor`）：`getRoleCodes` 走 Mapper 查询；`getPermissionCodes` 走角色→权限常量映射（USER/AUTHOR/ADMIN，含 `blog:article:audit` 等）；对 `userId == CommonConstants.SUPER_ADMIN_ID` 返回 super_admin / `*:*:*` 双保险；常量旁注释"后续补表"。
  - 模块：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/rpc/UserRpcServiceImpl.java`
  - 验收：`mvn clean install -DskipTests -pl spring-cloud-alibaba/spring-cloud-services/spring-cloud-system -am`
- [x] 2.3 system POM 增加 `org.apache.dubbo:dubbo-spring-boot-starter` 与 `spring-cloud-common-dubbo` 依赖（不覆盖版本）。
  - 模块：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/pom.xml`
  - 验收：`mvn dependency:tree -pl spring-cloud-alibaba/spring-cloud-services/spring-cloud-system` 可见 dubbo 依赖
- [x] 2.4 启动类 `SpringCloudSystemApplication` 增加 `@EnableDubbo`。
  - 模块：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/SpringCloudSystemApplication.java`
  - 验收：`mvn clean install -DskipTests -pl spring-cloud-alibaba/spring-cloud-services/spring-cloud-system -am`

## 3. StpInterface 改造

- [x] 3.1 common-satoken POM 增加 `spring-cloud-common-dubbo` 与 `org.apache.dubbo:dubbo-spring-boot-starter`（无循环：dubbo 只依赖 core）；若 `sa-token-redis-jackson` 未传递 Spring Data Redis，显式加 `spring-boot-starter-data-redis`。
  - 模块：`spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-satoken/pom.xml`
  - 验收：`mvn clean install -DskipTests -pl spring-cloud-common/spring-cloud-common-satoken -am`
- [x] 3.2 `StpInterfaceImpl` 改造：`@DubboReference(check=false, timeout=3000)` 注入 `UserRpcService`；`getRoleList`/`getPermissionList` 保持超管（loginId=0）快捷返回，非超管走「Redis 缓存（Key=`CacheKeyConstants.USER_ROLES`/`USER_PERMS`+userId，TTL 1800±10% 随机）未命中 → Dubbo 回源 → 回填」；RPC 异常精确捕获，返回空列表 + WARN 不阻断。
  - 模块：`spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-satoken/src/main/java/com/xytang/common/satoken/stp/StpInterfaceImpl.java`
  - 验收：`mvn clean install -DskipTests -pl spring-cloud-common/spring-cloud-common-satoken -am`

## 4. Nacos 配置快照

- [x] 4.1 `spring-cloud-system.yaml` 补 dubbo 段：`application.name`、`protocol tri:20882`、`registry/config-center/metadata-report`（Nacos 认证三处参数，对齐 article）。
  - 模块：`script/sql/mysql/03-nacos-config.sql`
  - 验收：执行 4.3 后 Nacos 控制台 `spring-cloud-system.yaml` 含 dubbo 段
- [x] 4.2 `spring-cloud-auth.yaml` 补 dubbo consumer 段：`application.name` + `registry/config-center/metadata-report`（Nacos 认证参数）+ `consumer.check=false/timeout=3000`（auth 无 protocol 端口）。
  - 模块：`script/sql/mysql/03-nacos-config.sql`
  - 验收：执行 4.3 后 Nacos 控制台 `spring-cloud-auth.yaml` 含 dubbo 段
- [x] 4.3 重放 Nacos 配置快照：`docker exec -i sca-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql`。
  - 验收：命令退出码 0，Nacos 控制台可见两份配置更新

## 5. 核心管理端点补角色注解

- [x] 5.1 `ArticleController` 的文章审核（`POST /{id}/audit`）与待审核文章列表端点补 `@SaCheckRole("ADMIN")`。
  - 模块：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-article/src/main/java/com/xytang/article/controller/ArticleController.java`
  - 验收：`mvn clean install -DskipTests -pl spring-cloud-alibaba/spring-cloud-services/spring-cloud-article -am`
- [x] 5.2 `CommentController` 的评论审核端点补 `@SaCheckRole("ADMIN")`。
  - 模块：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-comment/src/main/java/com/xytang/comment/controller/CommentController.java`
  - 验收：`mvn clean install -DskipTests -pl spring-cloud-alibaba/spring-cloud-services/spring-cloud-comment -am`

## 6. 编译与验收

- [x] 6.1 全量编译 + checkstyle：`mvn clean install -DskipTests`（根目录 `spring-cloud-alibaba/`）。
  - 验收：命令退出码 0，无 checkstyle 违规
- [x] 6.2 启动验证：基础设施 healthy → 启动 system → 启动 article/comment；登录 bobuser(USER) 调审核接口期望 403、admin(ADMIN) 期望 200、root(超管) 期望 200；Redis `keys 'spring-cloud:auth:user:*'` 有角色/权限缓存。
  - 验收：三类账号行为符合预期，Redis 缓存存在且 TTL≈30min（已通过 comment 审核接口验证：bobuser→403/21012、admin→404 评论不存在(权限放行)、root→404(权限放行)；Redis roles:3=["USER"] TTL 1635s）
- [x] 6.3 确认 Nacos 服务列表可见 `UserRpcService` 提供者（system 实例注册成功）。
  - 验收：Nacos 控制台 `sca-dev` 命名空间服务列表含 system 的 Dubbo 服务（已确认 `providers:com.xytang.common.dubbo.UserRpcService::`，system 日志 Register ServiceBean UserRpcService + tri:20882）