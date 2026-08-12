# Change O2 Proposal: fix-p2-backend-cp2-heavy

## 1. Why

本 Change 打包 3 条后端 P2 重项（C-P2-04/05 + 新增 C-P2-12）。**探查显示 C-P2-04 主体已互通（key 前缀一致 + 共享 common-redis + 同一 Redis 实例），剩余为「常量漂移风险 + RedisOperator 未覆盖」；C-P2-12 现有实现已安全，核查闭环；C-P2-05 为真实缺口（网关零限流/零熔断/零超时/零大小限制）。**

| ID | 现状（探查证据） | 影响 |
|---|---|---|
| C-P2-04 | auth `LoginRiskServiceImpl.java:59` 硬编码 `AuthConstants.LOGIN_FAIL_PREFIX`；system `UserServiceImpl.java:50-52` **私有硬编码** `"auth:login:fail:"`/`"auth:login:lock:"`（注释称对齐 AuthConstants 但未引用）；auth 侧用裸 `stringRedisTemplate.increment`（违反 C-P1-04 RedisOperator 统一封装） | key 当前巧合一致（同前缀同库同 serializer），但无单一数据源：任一服务改前缀即静默失联；auth 侧 Redis 故障时登录风控裸调无降级 |
| C-P2-05 | gateway `application.yml` 无 `httpclient` 超时 / `spring.codec` 大小限制 / 限流 / 熔断；pom 无 `data-redis-reactive`、无 resilience4j（但有 sentinel-gateway） | 网关无防护：单用户刷爆后端、上游慢服务拖垮全部路由、超大请求体打爆内存 |
| C-P2-12 | `AuthServiceImpl.refreshToken:289-337` `getAndDelete` **一次性消费** + 校验 + doLogin rotate；`logout`/`updatePassword`/`kickout` 三链路均调 `cleanupAllRefreshTokensForUser`（:350-364 批量删除）；refresh 时同步从反向 Set 解绑 | **登出后旧 RT 立即失效**（后端 logout 已调用时）；JTI zset 黑名单属双保险，现有一次性消费 + 三链路清理已阻止重放，无需新增 |

## 2. What Changes

### 2.1 C-P2-04 常量单一数据源 + RedisOperator 迁移
**文件 1：`spring-cloud-common/spring-cloud-common-core/src/main/java/com/xytang/common/core/constant/CacheKeyConstants.java`**
- 新增 `LOGIN_FAIL_PREFIX = "auth:login:fail:"`、`LOGIN_LOCK_PREFIX = "auth:login:lock:"`（注释：auth 风控与 system 解锁共同消费，修改两服务必须同步）

**文件 2：`spring-cloud-auth/src/main/java/com/xytang/auth/constant/AuthConstants.java`**
- `LOGIN_FAIL_PREFIX`/`LOGIN_LOCK_PREFIX` 改为引用 `CacheKeyConstants`（或删除，由引用方直接使用 CacheKeyConstants）

**文件 3：`spring-cloud-auth/src/main/java/com/xytang/auth/service/impl/LoginRiskServiceImpl.java`**
- 裸 `StringRedisTemplate` → `RedisOperator`（final + RequiredArgsConstructor）
- `increment`/`set(key,val,15min)`/`delete` 全部走 RedisOperator（内部 NonTransientDataAccessException 单 catch 降级，外层不再 catch）
- 行为不变：首失败设 15min TTL；≥5 次锁 15min；成功登录 clearFailure

**文件 4：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/service/impl/UserServiceImpl.java`**
- 私有常量 `LOGIN_FAIL_PREFIX`/`LOGIN_LOCK_PREFIX` 删除，改引用 `CacheKeyConstants`（:260-261 及 :330-331 的 redisOperator.delete 调用点）

### 2.2 C-P2-05 网关四件套
**文件 5：`spring-cloud-gateway/pom.xml`**（版本由 BOM 管理，不写 version）
- 新增 `spring-boot-starter-data-redis-reactive`（RequestRateLimiter 依赖）
- 新增 `spring-cloud-starter-circuitbreaker-reactor-resilience4j`（熔断）

**文件 6：`spring-cloud-gateway/src/main/resources/application.yml`**
- 全局超时：`spring.cloud.gateway.httpclient.connect-timeout: 3000` + `response-timeout: PT5S`
- 请求体：`spring.codec.max-in-memory-size: 5MB`（与 B-P2-07 前端 5MB 双端对齐）
- 限流：`RequestRateLimiter` filter 应用于写路由（system/blog 的 POST/PUT/DELETE），`spring.cloud.gateway.routes` 内配置 `RequestRateLimiter` args（replenishRate/burstCapacity），KeyResolver Bean 按 `X-Login-Id`（登录）/IP（游客）
- 熔断：`CircuitBreaker` filter 应用于 blog/system 读路由，fallback 走全局兜底（R 包装 GW_DOWNSTREAM_UNAVAILABLE 503）

**文件 7：`spring-cloud-gateway/src/main/java/com/xytang/gateway/config/GatewaySecurityConfig.java`（或新建 RateLimiterConfig）**
- `KeyResolver` Bean：优先 `X-Login-Id` 请求头 → 否则 `RemoteAddress`（游客 IP 维度）

### 2.3 C-P2-12 核查闭环（无代码改动）
- 证据：refreshToken getAndDelete 一次性消费（:295）、三链路 cleanupAllRefreshTokensForUser（logout:209-216 / updatePassword:274 / kickout:284）、refresh 反向 Set 解绑（:309-315）
- 结论：现有实现已阻止旧 RT 重放；zset JTI 黑名单不必要 → checklist 加行标 ✅ 并注明核查结论

## 3. Capabilities

- 风控 key 单一数据源：auth/system 改前缀一处生效，杜绝静默失联
- auth 登录风控 Redis 故障降级（RedisOperator），不再裸调 500
- 网关写路由限流（默认 60/s 令牌桶，可配）；读路由熔断（5s 超时 + 5MB 上限）
- Refresh Token 安全链路核查闭环

## 4. Impact / 兼容性

- CacheKeyConstants 新增常量：无冲突（新增键）
- AuthConstants 引用调整：auth 内部引用方（LoginRiskServiceImpl）同步改，无外部依赖
- gateway 新依赖：BOM 管版本，无版本冲突；ReactiveRedis 与既有 lettuce 共存（不同 bean）
- RequestRateLimiter 需要 Redis 可用：Redis 挂 → 限流模块降级（SCG 默认行为是拒绝请求？需验证——设计 D3 处理）
- 限流阈值默认值选择：登录/注册接口 60/s 容易被合法用户误伤？写路由限流按用户维度 60/s 足够（正常用户不会 60 写/s）

## 5. Non-Goals

1. ❌ 不新增 RedisOperator zset 方法（C-P2-12 核查无需）
2. ❌ 不做 Sentinel 网关规则（已有依赖但规则下发链路复杂，RequestRateLimiter + Resilience4j 更标准可验收）
3. ❌ 不调整现有 10 条路由的 uri/StripPrefix（只加 filter）
4. ❌ 不加全局 RequestLog 之外的日志埋点
5. ❌ 不写网关 WebTestClient 单测（无既有基建，门禁=compile+checkstyle）