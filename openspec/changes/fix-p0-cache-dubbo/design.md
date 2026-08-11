## Context

1. **权限缓存 TTL 30 分钟基准**：见 [StpInterfaceImpl.java Line 33-37](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-satoken/src/main/java/com/xytang/common/satoken/stp/StpInterfaceImpl.java#L33-L37) — `CACHE_TTL_BASE = 1800s (30min)`，`CACHE_TTL_JITTER = ±180s`。Key 命名规范：`CacheKeyConstants.USER_ROLES = spring-cloud:auth:user:roles:` 与 `USER_PERMS = spring-cloud:auth:user:perms:`（见 [CacheKeyConstants.java Line 16-19](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-core/src/main/java/com/xytang/common/core/constant/CacheKeyConstants.java#L16-L19)）。
2. **Caffeine 文章列表本地缓存配置基线**：见 ArticleServiceImpl 字段 `Cache<String, PageResult<ArticleVO>> articleListCache`，CaffeineConfig 设置的最大条目和 TTL：需检查 `CaffeineConfig.java`（若无则默认 5 分钟，按代码注释写的 5min 为准）。
3. **Dubbo Reference 注解命名**：项目用的是 `@org.apache.dubbo.config.annotation.DubboReference`（非 Spring Cloud Alibaba 早期的 `@Reference`），`check=false, timeout=3000` 已在 StpInterfaceImpl 上用过，本次保持一致。
4. **StpInterfaceImpl 已经 catch RpcException 作为** 合规参考代码（Line 111-115）。ArticleServiceImpl.notifyArticleAuthor（Line 643-659）也已 catch RpcException。我们的修复严格对齐「仅 catch RpcException，不扩大到 RuntimeException」。
5. **Redis 模糊查询删除 KEYS 命令**：生产环境禁用 `KEYS`，用 `SCAN` 遍历。PermissionCacheEvictor 的 evictAllUsers 必须基于 `StringRedisTemplate.scan(ScanOptions.scanOptions().match(pattern).count(200).build())` 实现，**禁止用 keys * 命令**，避免在生产集群中阻塞 Redis 主节点。

## Goals / Non-Goals

**Goals:**
1. **C-P0-02-1 权限缓存**：管理员在 UI 中执行「角色 CRUD / 菜单 CRUD / 用户角色变更」操作后，被影响用户的下一次请求**不返回旧缓存**（Redis Key 已删，走 getCachedOrRpc 回源 Dubbo 重算）。
2. **C-P0-02-2 文章列表缓存**：用户发布/删除/隐藏/精选/改文章后，立即 `invalidateAll()` 清掉 JVM 本地缓存，**刷新首页或列表页（按任意排序维度）立即看到新状态**。
3. **C-P0-03 RPC 兜底**：模拟 system 服务停止的情况（Dubbo 无 provider），调用 `/follows`、`/notifications`、`/users/{id}/profile` 等接口，**HTTP 返回 200 + R.fail 或 R.ok(空列表)，绝不能 500**。

**Non-Goals:**
- 不做缓存双写回填（删除 Key 比回填简单，P0 目标一致）
- 不做文章列表缓存的「按 authorId / sort 维度局部失效」（invalidateAll() 足够简单）
- 不实现 Dubbo fallback class 类级别的 @DubboReference(mock = "...")，保持侵入最小

## Decisions

### D1 权限缓存失效的粒度：用户级 vs 全量级

| 触发场景 | 调用方法 | 理由 |
|----------|---------|------|
| 用户 CRUD（/users/* 上的 create/update roleId/delete/kickout/reset/setStatus） | `evictUser(userId)` | 只会影响这一个用户的角色/权限，精准失效单用户 |
| 角色 CRUD（/roles/*） | `evictAllUsers()` | 无法简单枚举「持有该角色的所有用户 ID」（需要多表 JOIN 扫 system_user_role），当前 P0 简化为全量失效；**扫 Redis SCAN 成本 O(N) 可接受**（活跃用户通常 <10k，scan 200/page 很快） |
| 菜单 CRUD（/menus/* tree/create/update/delete） | `evictAllUsers()` | 菜单 perms 被所有持有其角色的用户影响 → 全量失效最简单 |

**替代方案**：在 RoleService.updateById() 后查 sys_user_role 表拿到 userIds 再 evictUser(userIds) → 否决：需要额外依赖 UserRoleMapper/RoleMenuMapper，改动面更大；对 P0 来说 Redis SCAN 性能可接受，后续再精细化。

### D2 evictAllUsers 的 Redis 实现：SCAN + UNLINK（非 DEL）

禁止 `KEYS "spring-cloud:auth:user:perms:*"`（生产会阻塞主节点），改为：
```java
try (Cursor<String> cursor = stringRedisTemplate.scan(ScanOptions.scanOptions()
        .match(CacheKeyConstants.USER_PERMS + "*")
        .count(200).build())) {
    Set<String> keys = new HashSet<>();
    cursor.forEachRemaining(keys::add);
    if (!keys.isEmpty()) stringRedisTemplate.delete(keys);
}
// USER_ROLES:* 同样逻辑处理一次
```
- 用 `delete(Collection<String>)` 批量删除，比逐条 DEL 少 99% RTT
- 若项目 Redis 版本 ≥ 6.2 可用 `UNLINK` 异步删除（后续优化）；当前 4.0+ 的 delete() 已够

### D3 文章列表缓存清理时机（6 处）

只清 `PageResult<ArticleVO>`（articleListCache）：**阅读量/点赞/收藏数不清理**（它们是 MySQL+Redis 计数合并，展示最终一致性，不在本地缓存里）。

| 写操作方法 | 是否触发清理 | 说明 |
|-----------|-------------|------|
| `create(ArticleCreateDTO, authorId)` 发布路径（Line 241） | ✅ | 新文进列表 |
| `updateArticle(...)` 所有分支（Line 290-319） | ✅ | 改标题/封面/草稿转发布/发布转草稿 都会影响列表展示 |
| `updateDraft(...)` → 草稿发布分支（Line 338-346） | ✅ | 草稿变发布，新文进列表 |
| `delete(articleId, userId)` | ✅ | 文章消失 |
| `toggleFeature()` 精选切换 | ✅ | 精选影响 HOT 排序的列表 |
| `toggleHide()` 隐藏切换 | ✅ | 隐藏直接出/入公开列表 |
| `toggleLike() / toggleFavorite()` | ❌ | 不影响文章分页列表的记录集合，只影响每条的计数（计数不缓存） |
| `pageMyArticles() / pageMyDrafts() / pageMyLikes() / pageMyFavorites()` 分页读 | ❌ | 不写本地缓存，不用清理 |

### D4 C-P0-03 兜底策略对照表

| 位置 | catch 什么异常 | 降级返回 |
|------|----------------|---------|
| FollowServiceImpl.requireUser()（Line 195） | `RpcException` | 视为空集合 → 抛 `UserNotFoundException`（语义和原调用等价）|
| FollowServiceImpl.getProfile()（Line 170） | `RpcException` | 返回空集合 `List.of()`，进入 users.isEmpty() 分支 → 抛 UserNotFoundException |
| FollowServiceImpl.resolveUsers()（Line 205） | `RpcException` | 返回空列表 → 粉丝/关注列表显示 0 条带兜底占位头像 |
| FollowServiceImpl.notifyFollowed（Line 103） | 将原有的 `catch(RuntimeException)` **收紧**为 `catch(RpcException)`（符合项目红线） | 返回 void，只记 WARN 日志 |
| NotificationServiceImpl.notify()（Line 63） | `RpcException` | senderNickname 保持空串 fallback |
| NotificationServiceImpl.pageMessages()（Line 117-119） | `RpcException` | 降级 `Map.of()` 匿名展示所有发送方 |

## 两拍验收脚本（SHALL 通过命令行可复现）

### C-P0-02-1 权限缓存验收（Redis 必须可连，2 个用户）
```bash
# 1. 先让普通用户调一次接口 → Redis 写入 USER_ROLES & USER_PERMS 缓存
curl -s -H "Authorization: Bearer $JWT_NORMAL" http://localhost:8080/api/system/users/me | jq .
# 2. 查 Redis（验证缓存确实存在）
redis-cli KEYS "spring-cloud:auth:user:roles:*"     # 应该能看到至少 1 条
redis-cli KEYS "spring-cloud:auth:user:perms:*"

# 3. 管理员修改角色：新增一个测试角色 ROLE_TEST
curl -X POST -H "Authorization: Bearer $JWT_ADMIN" \
  -H "Content-Type: application/json" \
  -d '{"name":"测试角色","roleCode":"ROLE_TEST","description":"test"}' \
  http://localhost:8080/api/system/roles
# 4. 立即查 Redis：所有 USER_ROLES:* USER_PERMS:* 必须全被删除
# 预期: KEYS 两条命令返回 (empty list or set)
redis-cli KEYS "spring-cloud:auth:user:roles:*"
redis-cli KEYS "spring-cloud:auth:user:perms:*"

# 5. 普通用户再调一次 → 缓存未命中回源，新的角色权限立即生效
curl -s -H "Authorization: Bearer $JWT_NORMAL" http://localhost:8080/api/system/users/me | jq .
```

### C-P0-02-2 文章列表验收
```bash
# 1. 列表请求两次（第一次打 DB，第二次走本地 Caffeine）
curl -s http://localhost:8080/api/blog/articles?page=1\&size=10\&sort=HOT > /tmp/hot1.json
curl -s http://localhost:8080/api/blog/articles?page=1\&size=10\&sort=HOT > /tmp/hot2.json
diff /tmp/hot1.json /tmp/hot2.json   # 预期相同（第二次走缓存）

# 2. 管理员切换某文章隐藏
curl -X POST http://localhost:8080/api/blog/articles/123/hide -H "Authorization: Bearer $JWT_ADMIN"
# 3. 立即再请求 HOT 1 页 → 走 DB 不命中缓存，文章 123 从列表消失
curl -s http://localhost:8080/api/blog/articles?page=1\&size=10\&sort=HOT | jq ".data[].id" | grep -v 123
# 预期 grep 找不到 id=123
```

### C-P0-03 RPC 兜底验收（Dubbo 无 provider 模拟）
```bash
# 1. 停掉 system 服务（模拟 system 宕机）→ Dubbo 找不到 UserRpcService/SocialRpcService provider
# 2. 调用 follows/followers（pageFollowers 走 resolveUsers）
curl -s http://localhost:8080/api/blog/users/1/followers?page=1\&size=20 | jq .
# 预期: HTTP 200，R 结构 code != 500；data.list=[] 空列表（不 500 白屏）
# 3. 调用 profile（走 getProfile + socialRpc.getBriefByIds）
curl -s http://localhost:8080/api/blog/users/1/profile | jq .
# 预期: HTTP 200；要么 code=404 UserNotFound（因为 system 宕机视为不存在）；要么 data=基础信息 + 头像空
# 4. 调用 notifications/pageMessages（走 NotificationServiceImpl.pageMessages）
curl -s -H "Authorization: Bearer $JWT_NORMAL" http://localhost:8080/api/blog/notifications?page=1\&size=20 | jq .
# 预期: HTTP 200，列表不为空时 senderAvatar/senderNickname 为空串，绝不 500
```
