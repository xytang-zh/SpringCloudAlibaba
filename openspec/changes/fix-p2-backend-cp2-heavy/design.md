# Change O2 Design: fix-p2-backend-cp2-heavy

## Context

### 后端三条红线（强制）
1. 0 `@Autowired` → `@RequiredArgsConstructor` + final
2. 0 `throw new RuntimeException` → BizException
3. 0 `catch(Exception|Throwable)` → 单 catch 最小异常类

### 现状证据（探查 file:line）

| 问题 | 文件 | 锚点 |
|---|---|---|
| C-P2-04 | `spring-cloud-auth/.../LoginRiskServiceImpl.java` | `:32` 注入 StringRedisTemplate、`:58-78` recordFailure（increment + TTL + lockKey）、`:86-91` clearFailure |
| C-P2-04 | `spring-cloud-auth/.../AuthConstants.java` | `:16/:18` LOGIN_FAIL_PREFIX / LOGIN_LOCK_PREFIX |
| C-P2-04 | `spring-cloud-system/.../UserServiceImpl.java` | `:50-52` 私有硬编码两前缀、`:260-261` unlock 删除、`:330-331` resetSuperAdmin 删除 |
| C-P2-04 | `spring-cloud-common-core/.../CacheKeyConstants.java` | 无 login:fail/lock 条目 |
| C-P2-05 | `spring-cloud-gateway/src/main/resources/application.yml` | 10 条路由无 filter；无 httpclient/codec 配置 |
| C-P2-05 | `spring-cloud-gateway/pom.xml` | 无 data-redis-reactive / resilience4j；有 sentinel + sentinel-gateway |
| C-P2-12 | `spring-cloud-auth/.../AuthServiceImpl.java` | `:289-337` refreshToken、`:295` getAndDelete、`:309-315` 反向 Set 解绑、`:350-364` cleanupAllRefreshTokensForUser、`:209-216` logout、`:274` updatePassword、`:284` kickout |

### RedisOperator 相关方法（common-redis，Change F 交付）
`increment(String)`、`set(String,String,Duration)`、`delete(String)`、`hasKey(String)` —— C-P2-04 迁移所需方法齐全；内部 NonTransientDataAccessException 单 catch 降级。

### 网关路由现状（application.yml）
10 条路由：auth / system / article / comments / blog / monitor-ws 等，全部 `uri: lb://xxx` + `StripPrefix=2`，无任何 filter。

## Goals
- **G1**：风控 key 常量统一到 CacheKeyConstants，auth/system 双端引用
- **G2**：LoginRiskServiceImpl 全量 RedisOperator 化
- **G3**：网关超时/大小/限流/熔断四件套落地
- **G4**：C-P2-12 核查闭环

## Decisions

### D1: C-P2-04 常量放 common-core 而非 common-dubbo
CacheKeyConstants 已在 common-core（其他服务共用），新增两键符合既有模式。AuthConstants 保留类（其他常量还在），LOGIN_FAIL_PREFIX/LOGIN_LOCK_PREFIX 两项改为 `= CacheKeyConstants.LOGIN_FAIL_PREFIX` 引用（保持 auth 内部引用点不变，最小改动）——或直接删除两项、引用方改用 CacheKeyConstants。**选后者**（删除双份定义，单一数据源彻底化）：LoginRiskServiceImpl 两处引用改 CacheKeyConstants。

### D2: LoginRiskServiceImpl 迁移后不保留外层 catch
RedisOperator 内部已单 catch 降级（返回 null/0/false），外层再 catch 属冗余。原 recordFailure 的 increment 语义：Redis 挂 → 计数失败 → 不锁用户（降级放行），符合「缓存故障不雪崩」原则。**行为变化**：原裸调 Redis 挂会抛 500（登记失败），迁移后降级放行——这是期望改进（C-P1-04 目标），非回归。

### D3: 限流选择 RequestRateLimiter（Sentinel 弃用）
- 已有 sentinel-gateway 依赖，但 Sentinel 规则需 dashboard/Nacos 下发，本地验收链路复杂
- RequestRateLimiter 是 SCG 标准：yaml 声明即生效，KeyResolver 一个 Bean，Redis 计数可 curl 验收（429）
- **Redis 挂时行为**：RequestRateLimiter 内部 Redis 异常 → 默认**拒绝**（fail-closed）。为对齐「网关 Redis 挂不雪崩」原则，配置 `spring.cloud.gateway.filter.request-rate-limiter.deny-empty-key: false`（空 key 放行）+ 接受 Redis 挂掉时限流失效（网关本身不 500）。验收不覆盖 Redis 挂场景（属降级边界，注释说明）
- 限流阈值：写路由 `replenishRate: 60, burstCapacity: 120`（按用户维度，正常写操作 << 60/s）

### D4: 熔断用 Resilience4j CircuitBreaker + 全局 fallback
- `spring-cloud-starter-circuitbreaker-reactor-resilience4j` + yaml：默认 `failureRateThreshold: 50, slidingWindowSize: 10, waitDurationInOpenState: 10s`（保守默认）
- 应用于 blog/system 读路由，`fallbackUri: forward:/fallback/busy`（网关本地 fallback controller 返回 R 包装 503 GW_DOWNSTREAM_UNAVAILABLE）——参考 BizCode.GW_DOWNSTREAM_UNAVAILABLE(50006,503)
- 新建 `spring-cloud-gateway/src/main/java/com/xytang/gateway/controller/FallbackController.java`（线程安全：WebFlux 下返回 Mono<R>）

### D5: KeyResolver 用户维度
```java
KeyResolver：exchange → exchange.getRequest().getHeaders().getFirst("X-Login-Id") 非空 → Mono.just("u:" + id)
否则 → Mono.just("ip:" + remoteAddress)
```
网关已透传 X-Login-Id（白名单游客无此头 → IP 维度）。类命名 `UserKeyResolver`，放 `com.xytang.gateway.config`。

### D6: C-P2-12 核查结论（无代码改动）
三链路证据 + getAndDelete 一次性消费 → 旧 RT 无法重放；zset 黑名单仅防「前端清 localStorage 但不调 logout」的边角场景，该场景下攻击者需先拿到 RT 明文（随机 64 位），威胁模型不成立 → 不加。checklist 加行 C-P2-12 标 ✅ 注明核查。

## 三章两拍验收

### 三章（静态断言）
- 章 1：`grep -n "LOGIN_FAIL_PREFIX\|LOGIN_LOCK_PREFIX" spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-core/src/main/java/com/xytang/common/core/constant/CacheKeyConstants.java` 命中；`grep -rn "auth:login:" spring-cloud-alibaba/spring-cloud-auth/src/main/java/com/xytang/auth/ spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/java/` 仅剩 CacheKeyConstants 定义处（auth 硬编码与 system 私有常量消失）；`grep -n "RedisOperator" spring-cloud-alibaba/spring-cloud-auth/src/main/java/com/xytang/auth/service/impl/LoginRiskServiceImpl.java` 命中、`StringRedisTemplate` 0
- 章 2：`grep -n "request-rate-limiter\|circuitbreaker\|connect-timeout\|max-in-memory-size" spring-cloud-gateway/src/main/resources/application.yml` 全部命中；`grep -n "data-redis-reactive\|resilience4j" spring-cloud-gateway/pom.xml` 命中
- 章 3：`ls spring-cloud-gateway/src/main/java/com/xytang/gateway/controller/` 含 FallbackController；`grep -n "KeyResolver" -r spring-cloud-gateway/src` 命中

### 两拍 curl（需 docker-compose 全量基础设施 + 4 服务启动）
- 拍 1（限流 429）：脚本循环 150 次 POST /api/auth/login（同一账号错误密码）→ 断言前若干次 200（业务码），超阈值后 HTTP 429（RATE_LIMIT 30001）
- 拍 2（超时/大小）：`curl -X POST --data-binary @8MB.bin http://localhost:8080/api/system/files/upload -H "Authorization: Bearer $AT"` → 413（超 5MB）；停 blog 服务后 GET /api/article/articles/1 → 熔断 fallback 503（GW_DOWNSTREAM_UNAVAILABLE）而非 500 超时重试风暴

## 门禁
- `mvn -pl spring-cloud-gateway,spring-cloud-auth,spring-cloud-services/spring-cloud-system,spring-cloud-common/spring-cloud-common-core,spring-cloud-common/spring-cloud-common-redis -am compile -DskipTests checkstyle:check -q`
- 红线自检：新增代码 0 @Autowired / 0 RuntimeException / 0 catch Exception