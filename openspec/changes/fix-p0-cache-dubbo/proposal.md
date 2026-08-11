## Why

基准提交 0c8e2d7（Change A 权限注解 + UserList Popconfirm 已提交）后，**缓存一致性 + RPC 兜底** 仍是 P0 级稳定性漏洞：

### 问题一：[C-P0-02] 两级缓存一致性缺失（管理操作后 30 分钟脏读）

- **权限缓存（Redis 分布式缓存）**：StpInterfaceImpl 将用户角色/权限缓存 TTL 30 分钟（±10% 抖动）。当管理员在后台：
  1. 新增角色 / 修改角色编码 → 该角色下所有用户的 `USER_ROLES:{userId}` 缓存仍然是旧角色
  2. 新增菜单权限 / 修改菜单 perms 字段 → 受影响用户的 `USER_PERMS:{userId}` 仍然是旧权限码
  3. 给用户分配新角色 / 回收用户角色 → **立即生效需要登出重登或等 30 分钟自然过期**
  结果：Change A 刚加的 `@SaCheckPermission("system:menu:manage")` 管理员操作完后，登录态仍是旧权限，看不到新菜单，属于典型功能哑炮。
- **文章列表缓存（JVM 本地 Caffeine）**：ArticleServiceImpl.page() 用本地缓存抗热点，但用户发布/删除/隐藏/精选/修改文章标题后，分页列表页仍展示 **5 分钟前的旧列表**（CaffeineConfig TTL），用户发完新文/删文/隐藏文后刷新首页看不到效果 = 立即 P0 投诉。

### 问题二：[C-P0-03] 4 处 Dubbo 调用无兜底 → 单点服务宕机拖垮整条链路

定位到 2 个 Service × 4 条路径（RPC 调用时未 catch RpcException）：

| Service | 方法 | 调用点 | 失败后当前行为 | 目标业务应该的降级行为 |
|---------|------|--------|----------------|-----------------------|
| FollowServiceImpl | requireUser | toggleFollow/pageXxx/getProfile | **抛 RuntimeException**，整个关注接口 500，自关注/取关/关注数计数都没法跑 | 降级为「目标用户不存在」或空列表，接口不 500 |
| FollowServiceImpl | getProfile | 用户资料页 | socialRpcService.getBriefByIds → 直接 500 白屏 | 降级为不展示昵称/头像（匿名用户），其余统计正常 |
| FollowServiceImpl | resolveUsers | 粉丝/关注列表分页 | 整个分页 500 白屏 | 降级为空列表或兜底占位头像 |
| NotificationServiceImpl | notify / pageMessages | 点赞/关注发消息 / 消息列表页 | ① notify：插入消息前查不到发送方昵称就空指针或 500；② pageMessages：整个消息页 500 白屏 | ① notify：降级 senderNickname=""（空昵称不影响展示），消息仍落库；② pageMessages：降级为空 Map，所有 sender 信息匿名展示 |

> 注：ArticleServiceImpl 的 notifyArticleAuthor / ArticleEsSyncService 已有 try-catch RpcException 兜底，属合规代码不在本次修复范围。

## What Changes

### C-P0-02-1 权限缓存失效（StpInterfaceImpl + RoleService/MenuService/UserService 写路径钩子）

新增**统一公共组件 `PermissionCacheEvictor`**（位于 spring-cloud-common-satoken 公共模块，便于 system 写路径直接复用）：
- 暴露两个方法：
  1. `evictUser(Long userId)` → 删除 `USER_ROLES:{userId}` + `USER_PERMS:{userId}` 两个 Redis Key（用户被重分配角色时调用）
  2. `evictAllUsers()` → **删除所有 USER_ROLES:* 和 USER_PERMS:* 前缀的 Key**（角色/菜单被 CRUD 时调用——因为任何角色/菜单变更都可能影响到持有该角色的任意用户，粒度粗是故意简化，后续可精细化到「按角色 → 扫持有用户」P1 优化）
- 在以下写路径调用钩子（覆盖所有能产生角色/权限/用户角色变更的入口）：
  - **RoleController 的 create/update/delete**：写成功后 `evictAllUsers()`
  - **MenuController 的 create/update/delete**：写成功后 `evictAllUsers()`
  - **UserController 的 create/update（改 roleId）/delete/resetPassword/setStatus/kickout**：写成功后 `evictUser(userId)`（改 roleId 时 evictUser）

### C-P0-02-2 文章列表 Caffeine 缓存失效

ArticleServiceImpl 新增 `evictArticleListCache()` 私有方法：
- `Cache<String, PageResult<ArticleVO>>` 暴露 `.invalidateAll()`（因分页缓存 key 维度太多（sort/page/size/authorIds），直接全量失效 JVM 本地缓存最简单，热点列表 1~2 次请求即可重建）
- 在以下写路径调用（覆盖一切「会改变列表结果」的动作）：
  1. `create()` 发布新文后
  2. `updateArticle()` 改文 / 删文进入草稿（updateArticle Line 290-319）后
  3. `updateDraft()` 草稿 → 发布（Line 338-346）发布成功后
  4. `delete()` 物理删除后
  5. `toggleFeature()` 精选切换（精选影响 sort=HOT 的热度排序）后
  6. `toggleHide()` 隐藏切换（隐藏直接影响是否进公开列表）后

### C-P0-03 4 处 Dubbo 调用兜底修复

参考 ArticleServiceImpl.notifyArticleAuthor 已有的 catch RpcException 模式：

| 文件 | 调用位置 | 修复方案 | 降级返回 |
|------|---------|---------|---------|
| FollowServiceImpl | requireUser（Line 195） | catch RpcException → 日志 WARN + 视为用户不存在抛 UserNotFoundException | 抛出 UserNotFoundException（业务语义对等） |
| FollowServiceImpl | getProfile（Line 170） | catch RpcException → 日志 WARN + 返回空 BriefDTO 集合（昵称/头像空），后续统计仍跑 | 空 BriefDTO（匿名展示） |
| FollowServiceImpl | resolveUsers（Line 205） | catch RpcException → 日志 WARN + 返回空列表 | 粉丝/关注列表页「查不到用户信息」占位，列表不 500 |
| NotificationServiceImpl | notify（Line 63） | catch RpcException → 日志 WARN + senderNickname="" | 消息仍落库，未读仍 +1，只是匿名展示，核心功能不丢 |
| NotificationServiceImpl | pageMessages（Line 118） | catch RpcException → 日志 WARN + 返回 Map.of()（所有 sender 信息匿名） | 消息列表照常展示，发送方头像/昵称匿名，不会整页 500 |

## Capabilities

### Modified Capabilities

- `stp-permission`（系统权限）：角色/菜单/用户角色写操作后立即失效 Redis 缓存，下一次请求即回源重算，**保证管理员操作后 30 秒内必生效**
- `blog-article-page`（博客文章列表）：文章 CRUD、状态流转、精选/隐藏后即时清空本地 Caffeine 缓存，**发布/删除后刷新首页立即看到效果**
- `blog-follows` / `blog-notification`（社交关注 + 消息）：system 服务未启动或 RPC 超时降级，接口不抛 500，仅缺失昵称/头像等展示信息或显示「用户不存在」

## Impact

| 模块 | 文件 | 变更统计（预估） |
|------|------|-----------------|
| spring-cloud-common-satoken | `com.xytang.common.satoken.cache.PermissionCacheEvictor` 新增组件 | 新建 ~45 行 |
| spring-cloud-system | RoleController / MenuController / UserController 写路径后调用 evict 钩子 | 3 个文件各 +3-6 行 |
| spring-cloud-blog | ArticleServiceImpl：6 处写路径调 evictArticleListCache() | +40 行（新增 evict 方法 + 6 处调用 + import Cache.InvalidateAll） |
| spring-cloud-blog | FollowServiceImpl：requireUser/getProfile/resolveUsers 共 3 处 Dubbo try-catch | +12 行 |
| spring-cloud-blog | NotificationServiceImpl：notify/pageMessages 共 2 处 Dubbo try-catch | +10 行 |

- 数据库 / Nacos / ES：无变更

## Non-goals

- 不做「按角色精准 evict 持有用户列表」的精细化缓存失效（P1 后续，当前 P0 全量 evictAllUsers 足够）
- 不引入二级缓存（Redis 做分布式，Caffeine 做本地）架构改造（后续 P2）
- 不实现 Dubbo 熔断限流（Sentinel 集成，属 P1 稳定性增强项）
- 不修复 FollowServiceImpl.notifyFollowed Line 103 的 catch(RuntimeException) 范围过大问题（只 catch RpcException，作为 C-P0-03 附加修正一并修掉，但不扩大到「禁止所有 RuntimeException catch」——那是 P2 红线检查范围）
