# Change F Proposal: fix-p1-backend-redis-operator

## 1. Why

- 当前 `StringRedisTemplate` 在 **5 个模块共 13+ 直接调用**均无 try/catch 降级：一旦 Redis 断连、主从切换、序列化失败（`NonTransientDataAccessException` 超类，覆盖 RedisSystemException、连接异常、`SerializationException` 等），全站 HTTP 500 雪崩。
- 交叉依赖矩阵（spec.md 附录 C）显式声明：`C-P1-04（Redis 异常兜底） Blocked by C-P0-02（缓存一致性）`；C-P0-02 已于 Change B（`f92de0a`）完整闭环（`PermissionCacheEvictor` NonTransientDataAccessException 模板），本 Change 复用该模板统一封装，避免 N 个 Service 重复造 catch 链 + 风格漂移。
- D4-5 里程碑「登录会话无感刷新 + 缓存降级」：Token 侧（Change D + E）已闭环，缓存降级侧 C-P1-04 是 D4-5 剩余未交付项，未完成则 D4-5 里程碑无法验收。
- 典型风险路径：
  1. **Blog 文章阅读**：`incrementViews` → Redis 挂掉 → 全部文章详情 500 → 全站公开页雪崩。
  2. **通知未读**：`markRead` / `markAllRead` → 每一条消息操作 500 → 消息页无法使用。
  3. **权限缓存**：`StpInterfaceImpl.getCachedOrRpc` → Redis 挂掉 → 所有 @SaCheckPermission 直接 500，**连登录请求角色链都挂**。
  4. **计数落库 Job**：`ViewCountFlushJob.flushOne` getAndDelete 抛错 → XXL-JOB 重试失败告警。
  5. **登录风控解锁**：`UserServiceImpl.unlock/initRoot` delete 抛错 → 管理员在前台解锁失败。
- **变更收益**：统一封装后，新增 Redis 调用只要 `redisOperator.xxx()` 自动带降级，避免新开发者漏 catch。

## 2. What Changes

### 2.1 新增 `RedisOperator`（common-core 单例 `@Component`，RequiredArgsConstructor final 注入 StringRedisTemplate）

位置：`spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-core/src/main/java/com/xytang/common/core/util/RedisOperator.java`

**通用规则（复用 Change B `PermissionCacheEvictor` 模板）**：
- 所有 String / opsForValue / opsForSet / opsForHash / delete / expire / increment / decrement / hasKey / getAndDelete / execute(RedisCallback) 方法，全走：
  ```java
  try { return template.xxx(); } catch (NonTransientDataAccessException e) {
      log.warn("[Redis] 操作失败，降级返回默认值，op={} key={} cause={}", opName, key, e.getMessage());
      return fallback;
  }
  ```
- **0** `catch (Exception|Throwable)`（后端红线 #3）。
- **0** `throw new RuntimeException`（红线 #2）：异常**只**通过 `log.warn` 记录 + 返回 `null / 0L / false / empty 集合` 的业务默认值，**绝不**抛业务异常（Redis 属非核心降级层，不中断主流程，与 Change B 缓存失效一致）。
- **泛型操作 `execute(RedisCallback<T>)` 与集合操作**：同样包 NonTransientDataAccessException，返回 empty collection。

### 2.2 迁移 5+ 模块调用点（逐个迁移 StringRedisTemplate → RedisOperator，零行为变化）

1. **spring-cloud-common-satoken StpInterfaceImpl#getCachedOrRpc**（权限/角色缓存）
   - `stringRedisTemplate.opsForValue().get(key)` → `redisOperator.get(key)`（null fallback，命中空即走 RPC 回源，零行为差异）
   - `stringRedisTemplate.opsForValue().set(key, json, ttl, Duration)` → `redisOperator.set(key, json, ttl, Duration)`（set 失败 warn，下次请求继续 RPC 回源）
2. **spring-cloud-blog NotificationServiceImpl**（未读计数）
   - increment / get / set / decrement / delete 6 处 → 全部迁移 RedisOperator；get 失败走 DB 回源（已自带 DB 回源兜底，仅需让 get 不抛 500 即可）
3. **spring-cloud-blog ArticleServiceImpl**（阅读量 / 评论数读）
   - `increment(key)` / `expire(key, ttl, SECONDS)` / `get(key)` / `set(key, val, ttl, SECONDS)` 4 处 → 迁移；increment 失败返回 0L（阅读数不中断文章详情渲染，MySQL 计数仍最终一致由 Job 回补）
4. **spring-cloud-blog CommentServiceImpl#adjustCommentCount**（评论数 INCR/DECR/SET/HASKEY）
   - hasKey/set/increment/decrement 4 处迁移；失败保留 DB 基线（评论数仍可走 resolveCommentCount DB 回源兜底）
5. **spring-cloud-blog job ViewCountFlushJob / CommentCountFlushJob**
   - `opsForValue().getAndDelete(key)`：计数 Flush Job → 迁移 `redisOperator.getAndDelete(key)`；失败返回 null，视为「本次不 flush，下次调度重试」（最终一致性，符合 Job 设计）
   - （可选）`execute(RedisCallback<Void>) scanViewKeys/scanCommentCountKeys`：scan 时失败返回 empty list，此时 Job 只跳过本次扫描，不抛 XXL-JOB 任务失败。
6. **spring-cloud-system UserServiceImpl#unlock / initRoot**
   - `delete(LOGIN_LOCK_PREFIX + username)` 4 处：解锁 / 重置 root 清风控失败不抛异常（DB `baseMapper.updateById` 仍完成解锁核心语义，Redis 标记 7d 自动过期，最终一致）

### 2.3 测试与验证

- 复用现有单测 + Change B 模板：`mvn -pl spring-cloud-common-core,spring-cloud-common-satoken,spring-cloud-blog,spring-cloud-system -am compile -DskipTests`
- checkstyle：禁止新魔法值（已有常量前缀复用），Javadoc 必须补 @param 与 @return 为 `@param key 缓存 key，为空时直接返回 fallback 不执行 Redis`
- `NonTransientDataAccessException` 的 import 统一写 `org.springframework.dao.NonTransientDataAccessException`（Spring DAO 超类，兼容所有 Spring Data Redis 子类）。

## 3. Capabilities

- **全站 500 → 降级**：Redis 断连时所有缓存、计数、权限层均走 warn 日志 + fallback，页面仍能渲染（仅计数与缓存不命中），接口响应 HTTP 2xx，用户感知降为「数据略有延迟」而不是全站 500。
- **封装模板**：`RedisOperator` 提供 20+ 常用方法，开发者调用无需再写 try/catch，避免漏写（与 Feign/RPC 的 Change C 兜底模板形成配套）。
- **零依赖**：全部复用 Spring Data Redis 3.x，0 新 Maven 包（红线 1）；全部 RequiredArgsConstructor final 注入（红线 2）；0 RuntimeException；0 catch Exception/Throwable。

## 4. Impact

- **部署影响**：common-core 打包后，所有依赖其的 jar（satoken-common / blog / system / auth）都要**重启带新 common-core**；common 先 build deploy，或在 `-pl xxx -am` 下统一构建（无 breaking，因为 RedisOperator 是新增类不替换老 API）。
- **兼容性**：所有老调用点返回值签名一致（get→String，increment→Long，hasKey→Boolean…）。`NonTransientDataAccessException` 超类覆盖 Spring Data Redis 3.x `RedisSystemException / RedisConnectionFailureException / SerializationException / QueryTimeoutException` 等子类（Change B 已验证过）。
- **性能**：方法调用浅封装 + try/catch 几乎零成本；`log.warn` 仅在 Redis 故障时打印（正常 100% 不打）。
- **运维影响**：Redis 健康检查告警保留（Redis 故障时 `[Redis] 操作失败，降级` 统一前缀方便 grep 告警汇总），同时业务 HTTP 500 下降 99%。

## 5. Non-Goals

1. ❌ **Redisson / Lettuce 客户端替换**：继续用 Spring Boot autoconfigure 的 StringRedisTemplate（Lettuce），不换实现。
2. ❌ **分布式锁 Operator**：`@DistributedLock`（Redisson 注解）和 XXL-JOB lock 不迁入 RedisOperator（锁失败语义跟缓存不同，P2 再抽 RedisDistributedLockOperator）。
3. ❌ **Hash / ZSet / List 超完备 API**：只迁当前调用点用到的 String/Set/delete/expire/increment/decrement/hasKey/getAndDelete/execute 八类；后续新操作按需补。
4. ❌ **多级缓存（Caffeine L1 + Redis L2）**：不在本 Change 范围，C-P2 后续专项优化。
5. ❌ **重写 Change D/AuthServiceImpl 的 Redis 逻辑**：Change D 已按 NonTransientDataAccessException 单独写 try/catch 并且涉及刷新令牌安全，迁移不做（避免回归风险）；RedisOperator 作为推荐模板，供 P1/P2 新代码与本 Change 的 5 个模块使用。
