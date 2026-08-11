# Change F Design: fix-p1-backend-redis-operator

## Context

1. **后端三条红线强制（openspec/config.yaml §1.0 + Change A-D 模板）：
   - RedLine 1：0 @Autowired → 所有 Bean 走 `@RequiredArgsConstructor` + final 字段；RedisOperator 作为 Spring Component 注入，final 字段。
   - RedLine 2：0 throw new RuntimeException(...) → Redis 缓存/计数属辅助层，失败 log.warn + fallback 默认值，**永远不抛 unchecked**（业务 BizException 仅由 Service 层核心数据异常抛出，如解锁时用户不存在 UserNotFoundException）。
   - RedLine 3：0 catch(Exception|Throwable) → 统一 `catch (NonTransientDataAccessException re)`（Spring DAO 超类；Change B PermissionCacheEvictor 已认证覆盖 Redis 连接、序列化、超时、系统异常全范围）；并列多 catch 严格避免（RedisSystemException extends 父类，已在 Change D 被编译器验证）。

2. **现状 5 模块风险清单（Grep + 文件阅读确认 13+ 未保护调用点）**：
   1. StpInterfaceImpl（权限缓存）：L103 get(key)、L118 set(key, json, ttl)
   2. NotificationServiceImpl：L84 increment、L95 get、L102 set、L159 decrement/L161 set、L178 delete
   3. ArticleServiceImpl：L190 increment、L194 expire、L203 get、L212 set
   4. CommentServiceImpl：L329 hasKey / L334 set / L337 increment / L339 decrement
   5. 两个 Job：ViewCountFlushJob L70 getAndDelete / L95 execute；CommentCountFlushJob L72 getAndDelete / L97 execute
   6. UserServiceImpl：L260 / L261 delete（解锁）、L330 / L331 delete（initRoot）

3. **最终一致性设计**：计数 / 未读 / 权限缓存全部有 DB 或 RPC 回源兜底。Redis 只是加速层，非事实源。失败降级返回 `null / 0L / false / empty` 不破坏最终一致性（Job 会补齐阅读/评论计数，权限 getCachedOrRpc 命中 null 即走 Dubbo 回源，未读 get 返回 null 直接 DB COUNT）。

## Goals / Non-Goals

- Goals：
  - G1：以上 13+ 调用 100% 迁入 RedisOperator，无裸 StringRedisTemplate 无 try/catch 代码（除 Change D auth 模块因安全语义不在 Change F 动）。
  - G2：任何 NonTransientDataAccessException 子类不导致 HTTP 500，统一 log.warn + 业务 fallback，保持原有主流程（DB / RPC / updateById）运行。
  - G3：checkstyle 0 违规（Javadoc @param/@return、魔法值常量化、catch 具体异常）。
- Non-Goals：见 Proposal §5（换客户端/锁/多级缓存/重写 Auth 模板/Hash 超完备 API 均不在范围内）。

## Decisions

### D1：RedisOperator 作为 Spring @Component（单例），而不是静态工具类

- 理由：Spring `StringRedisTemplate` 是线程安全单例，注入 RedisOperator 更容易被 Sonar/静态扫描定位依赖链（静态类 mock 困难，单元测试更麻烦）。

### D2：日志前缀统一 `[Redis]`，内容固定 4 段 `op | key | userId（可选）| cause`

- 例：`log.warn("[Redis] 操作失败，降级返回 null，op=getAndDelete key=spring-cloud:article:views:10086 cause={}", re.getMessage())`
- 前缀便于运维 grep 汇总、告警聚合（与 [Auth] [Dubbo] [Cache] 对齐 Change A-D 规范）。

### D3：对 execute(RedisCallback<T>)（SCAN 类）单独提供 `scanKeys` 方法

- ViewCountFlushJob、CommentCountFlushJob 用的是 `execute(RedisCallback<Void>)` + 内部 `scan`，为了避免 FlushJob 还写 try/catch 包 NonTransientDataAccessException，在 RedisOperator 提供 `scanKeys(String pattern, int limit)`：封装 SCAN + 返回 List<String>，失败返回 empty list（保证 Job 安全降级）。

### D4：迁移顺序（从风险高→低）

1. StpInterfaceImpl（全站权限拦截层，单点故障最严重）
2. NotificationServiceImpl / ArticleServiceImpl（高频访问，消息/文章详情页一旦 500 用户最明显）
3. CommentServiceImpl（评论发布/删除，低频但仍关键）
4. ViewCountFlushJob / CommentCountFlushJob（Job 失败不阻断用户但会引起告警风暴）
5. UserServiceImpl（解锁/initRoot 管理员低频操作，但最终仍迁移）

## 关键代码骨架

```java
// RedisOperator.java（common-core util 包）
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisOperator {
    private final StringRedisTemplate stringRedisTemplate;

    // String ops
    public String get(String key) {
        try { return stringRedisTemplate.opsForValue().get(key); }
        catch (NonTransientDataAccessException re) { log.warn("[Redis] op=get key={} cause={}", key, re.getMessage()); return null; }
    }
    public void set(String key, String value, long ttl, TimeUnit unit) {
        try { stringRedisTemplate.opsForValue().set(key, value, ttl, unit); }
        catch (NonTransientDataAccessException re) { log.warn(...); }
    }
    public Long increment(String key) {
        try { Long v = stringRedisTemplate.opsForValue().increment(key); return v == null ? 0L : v; }
        catch (NonTransientDataAccessException re) { log.warn(...); return 0L; }
    }
    // ... decrement / hasKey / delete / expire / getAndDelete / set(key,val,Duration) / scanKeys(pattern,limit)
}
```

## 三章两拍验收

- 章节 1：RedisOperator 全方法 Javadoc + NonTransientDataAccessException 单 catch
- 章节 2：上述 6 模块 13+ 调用点全部替换为 `redisOperator.xxx`
- 章节 3：单测（satoken StpInterfaceImplTest 与 Article/Notification 已有用例）无需新增，确保 `mvn -pl xxx -am test` 全通过

两拍 curl：
1. `curl -X GET http://localhost:9999/api/articles/100` → 先停 Redis（docker stop redis）→ 仍然返回 HTTP 200 + 文章详情（阅读数可能为 0，最终由 MySQL 提供）；
2. `curl -X POST http://localhost:9999/api/auth/login ...` → Redis 挂起时登录仍成功（StpInterfaceImpl 的 getCachedOrRpc 降级为 RPC 回源，无 500）。
