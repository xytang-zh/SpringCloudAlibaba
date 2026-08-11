## 1. C-P0-02-1 权限缓存清理

> 关联 Spec：[spec.md § C-P0-02](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/spec.md#c-p0-02)

### 任务 1.1 新增公共组件 PermissionCacheEvictor
- [ ] 1.1.1 在 `spring-cloud-common/spring-cloud-common-satoken/src/main/java/com/xytang/common/satoken/cache/` 下新建类 `PermissionCacheEvictor`
- [ ] 1.1.2 构造器注入 `StringRedisTemplate`
- [ ] 1.1.3 实现 `void evictUser(Long userId)`：`stringRedisTemplate.delete(List.of(USER_ROLES + userId, USER_PERMS + userId))`
- [ ] 1.1.4 实现 `void evictAllUsers()`：
  ```java
  // 遍历 USER_PERMS:* 和 USER_ROLES:* 两个前缀，禁止用 KEYS，走 SCAN
  for (String prefix : List.of(CacheKeyConstants.USER_PERMS, CacheKeyConstants.USER_ROLES)) {
      try (Cursor<String> cursor = stringRedisTemplate.scan(ScanOptions.scanOptions()
              .match(prefix + "*").count(200).build())) {
          Set<String> keys = new HashSet<>();
          cursor.forEachRemaining(keys::add);
          if (!keys.isEmpty()) stringRedisTemplate.delete(keys);
      }
  }
  ```
- [ ] 1.1.5 类加 `@Component`；编译通过：`mvn -T 1C compile -pl spring-cloud-common/spring-cloud-common-satoken -am -DskipTests` exit 0

### 任务 1.2 Role/Menu/Controller 写路径挂钩子 + UserController 改 roleId 时清缓存
- [ ] 1.2.1 `RoleController` 构造器注入 `PermissionCacheEvictor`（移除 `@RequiredArgsConstructor` 不兼容时，保持构造器注入方式；当前 RoleController 已经是 `@RequiredArgsConstructor`，加 final 字段即可）
- [ ] 1.2.2 RoleController 的 `create()/update()/delete()` 三个方法成功 return 前，执行 `cacheEvictor.evictAllUsers()`
- [ ] 1.2.3 `MenuController` 同 1.2.1-1.2.2，tree() 是读不用挂；`create/update/delete` 三个方法挂 `evictAllUsers()`
- [ ] 1.2.4 `UserController` 注入 `PermissionCacheEvictor`：
  - `create()`/`setStatus()`/`delete()`/`resetPassword()` → `evictUser(id)` 各挂一次
  - `update()` 如果 `updateDTO.getRoleId() != null`（改了角色）→ 额外执行 `evictUser(id)`；没改角色不用 evict
  - `kickout()` → `evictUser(id)`（踢下线同时清缓存，登录回来重新取权限）

### 任务 1.3 门禁 & 编译验证
- [ ] 1.3.1 编译：`mvn -T 1C compile -pl spring-cloud-services/spring-cloud-system,spring-cloud-common/spring-cloud-common-satoken,spring-cloud-auth -am -DskipTests` exit 0
- [ ] 1.3.2 Checkstyle：`mvn -T 1C checkstyle:check -pl spring-cloud-services/spring-cloud-system,spring-cloud-common/spring-cloud-common-satoken,spring-cloud-auth -am` 0 violations
- [ ] 1.3.3 自验代码：确保「禁止 catch Exception」红线未违反；所有删除都走 SCAN + 批量 delete；UserController 没改 roleId 不 evict（避免无谓回源）

---

## 2. C-P0-02-2 文章列表 Caffeine 缓存清理

### 任务 2.1 新增 `evictArticleListCache()` 私有方法
- [ ] 2.1.1 在 `ArticleServiceImpl` 加私有方法：`private void evictArticleListCache() { articleListCache.invalidateAll(); }`
- [ ] 2.1.2 在以下方法成功 return 前各调用一次：
  - `create()` 发布分支（Line 247 `return toVO(article);` 之前）
  - `updateArticle()` 三个 return 分支（Line 302 / 314 / 318）各一次（避免漏：可以在方法开头或结尾统一挂，但要注意事务回滚时不要清理——**事务提交后同步清理更安全**，这里统一放在每个分支的 return 前面调用即可）
  - `updateDraft()` 草稿→发布分支（Line 346 `return toVO(article);` 前）
  - `delete()` 最后 `syncAfterCommit(articleId);` 后再 evict
  - `toggleFeature()` 最后 return 前
  - `toggleHide()` 最后 return 前（`syncAfterCommit` 之后即可）
- [ ] 2.1.3 门禁：`mvn -T 1C compile -pl spring-cloud-services/spring-cloud-blog -am -DskipTests` exit 0
- [ ] 2.1.4 Checkstyle 0 violations

---

## 3. C-P0-03 4 处 Dubbo 调用兜底

### 任务 3.1 FollowServiceImpl 3 处修复 + notifyFollowed RuntimeException 收紧
- [ ] 3.1.1 `requireUser(Long userId)`：将 `socialRpcService.getBriefByIds(List.of(userId)).isEmpty()` 包 try-catch：
  ```java
  boolean empty;
  try {
      empty = socialRpcService.getBriefByIds(List.of(userId)).isEmpty();
  } catch (RpcException e) {
      log.warn("requireUser RPC 失败，降级为用户不存在，userId={}", userId, e);
      empty = true;
  }
  if (empty) throw new UserNotFoundException();
  ```
- [ ] 3.1.2 `getProfile(Long userId)`：Line 170 `socialRpcService.getBriefByIds(List.of(userId))` 包 try-catch：
  ```java
  List<UserBriefDTO> users;
  try {
      users = socialRpcService.getBriefByIds(List.of(userId));
  } catch (RpcException e) {
      log.warn("getProfile RPC 失败，降级为用户不存在，userId={}", userId, e);
      users = List.of();
  }
  ```
- [ ] 3.1.3 `resolveUsers(List<Long> ids)`：包 try-catch，失败返回 `List.of()`
- [ ] 3.1.4 `notifyFollowed(...)`：Line 103 原有 `catch (RuntimeException e)` → **收紧为** `catch (RpcException e)`，保持日志不变；如果后续有其他 RuntimeException 走上层 GlobalExceptionHandler 即可（符合红线：不 catch 大范围 RuntimeException）
- [ ] 3.1.5 编译门禁：`mvn -T 1C compile -pl spring-cloud-services/spring-cloud-blog -am -DskipTests` exit 0

### 任务 3.2 NotificationServiceImpl 2 处修复
- [ ] 3.2.1 `notify()` Line 61-65：senderNickname 缺省时的 `socialRpcService.getBriefByIds(...)` 包 try-catch，失败 fallback `senderNickname=""`
- [ ] 3.2.2 `pageMessages()` Line 117-119：socialRpcService.getBriefByIds(senderIds) 包 try-catch，失败降级 `senders = Map.of()`（所有 sender 匿名展示）
- [ ] 3.2.3 Checkstyle 0 violations

---

## 4. 收尾 & 回写 checklist

### 任务 4.1 质量门禁（跨 3 子模块）
- [ ] 4.1.1 `mvn -T 1C checkstyle:check -pl spring-cloud-common/spring-cloud-common-satoken,spring-cloud-services/spring-cloud-system,spring-cloud-services/spring-cloud-blog -am` exit 0
- [ ] 4.1.2 `mvn -T 1C test -pl spring-cloud-services/spring-cloud-system,spring-cloud-services/spring-cloud-blog -DfailIfNoTests=false` exit 0（NO TEST 也算通过）

### 任务 4.2 Git 规范提交 + checklist 更新
- [ ] 4.2.1 提交首行规范：
  ```
  fix(common-satoken,system,blog): [C-P0-02][C-P0-03] 权限+文章列表缓存清理 + 4处Dubbo兜底
  Body:
  - [C-P0-02-1] 新增 PermissionCacheEvictor: evictUser(userId) / evictAllUsers() (SCAN + 批量 delete 禁 KEYS)
  - [C-P0-02-1] Role/Menu/写路径挂 evictAllUsers; User 写路径按是否改 roleId 挂 evictUser
  - [C-P0-02-2] ArticleServiceImpl 6 处写路径 invalidateAll() 清空 Caffeine 列表缓存
  - [C-P0-03] FollowServiceImpl requireUser/getProfile/resolveUsers/notifyFollowed 4 处 catch RpcException 降级
  - [C-P0-03] NotificationServiceImpl notify/pageMessages 2 处 catch RpcException 匿名降级; notifyFollowed RuntimeException→RpcException 收紧
  See openspec/specs/project-audit-issues/spec.md#c-p0-02
  See openspec/specs/project-audit-issues/spec.md#c-p0-03
  ```
- [ ] 4.2.2 checklist 更新：C-P0-02 状态 ✅ 已修复待验 | 实际工时 0.6 | 认领 Trae | 关联本提交 hash | Change=fix-p0-cache-dubbo；C-P0-03 同理
- [ ] 4.2.3 本 Change A / Change B checklist 回写后，单独再做一个小 docs commit 把 checklist hash 填真实值（如上次 Change A 的 0c8e2d7 模式）
