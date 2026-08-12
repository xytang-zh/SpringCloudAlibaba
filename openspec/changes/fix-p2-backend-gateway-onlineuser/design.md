# Change M2 Design: fix-p2-backend-gateway-onlineuser

## Context

### C1: 后端三条红线（与 Change A-F 一致强制）
1. RedLine 1: 0 `@Autowired` → 全部 `@RequiredArgsConstructor` + `final` 字段注入
2. RedLine 2: 0 `throw new RuntimeException(...)` → 业务异常仅 `BusinessException`（本 Change 不涉及，Redis/网关全降级或用 R.fail）
3. RedLine 3: 0 `catch(Exception|Throwable)` → 网关/Redis 只 catch 具体异常：`NotLoginException`（Sa-Token 过期）、`NonTransientDataAccessException`（RedisOperator 已封装）

### C2: 现状静态证据（file:line 锚点）
**C-P2-01 3 对不匹配**：
1. application.yml gateway.security.ignore-paths 第 129 行 `/api/article/search` ↔ ArticleController:70 `@GetMapping("/search")` + 类级 `@RequestMapping("/articles")`（ArticleController.java:37）→ StripPrefix=2 需 `/api/article/articles/search` 才匹配
2. application.yml 第 128 行 `/api/article/columns/**` ↔ `**/ColumnsController.java` Glob 0 命中（无控制器）
3. application.yml 第 131 行 `/api/system/public/**` ↔ EnumController.java:24 `@RequestMapping("/enums")`（公开枚举无 `/public` 前缀）
4. AuthController.java:72 `@PostMapping("/auth/refresh")` 多了一层 `/auth` 嵌套（白名单 `/api/auth/**` 虽能通，但下游 StripPrefix=2 后实际路径 `/refresh` 不匹配 `/auth/refresh`，需 `/api/auth/auth/refresh` 才能命中，与业界惯例冲突）

**C-P2-02 误拦链路**：
SaAuthWebFilter.java:67-71 `if (isIgnorePath) → tryAuthenticateIfPresent` → 84-87 行「有 Authorization 头就 validateAndPassThrough」→ 97-116 行 validateAndPassThrough 的 NotLoginException → `onErrorResume` 一律 `HttpStatus.UNAUTHORIZED` 回写，无白名单旁路。

**C-P2-07 KEYS 阻塞**：
StatsServiceImpl.java:85 `StpUtil.searchTokenValue("", 0, -1, false)` → Sa-Token 内部 `stringRedisTemplate.keys(pattern)` 等价（grep `StpUtil.searchTokenValue` + Sa-Token 文档）。RedisOperator.scanKeys 已在 spring-cloud-common-redis:317 交付（Change F），本 Change 复用。

---

## Goals / Non-Goals

**G1 (C-P2-01)**：application.yml 白名单路径、AuthController refresh 路径，与 StripPrefix=2 + 下游 Controller 映射 100% 对齐，上述 3 个 URL 的 curl 由 404→200。

**G2 (C-P2-02)**：SaAuthWebFilter.filter 三步严格顺序 `isIgnorePath 放行优先 → token 过期 Lenient → validateAndPassThrough`；白名单 + 过期 Token = chain.filter 放行（不透传 X-Login-Id），不写 401。

**G3 (C-P2-07)**：StatsServiceImpl 全量 `StpUtil.searchTokenValue` 替换为 `RedisOperator.scanKeys(SA_TOKEN_LOGIN + "*", 200)`，口径 = key 数去重 loginId（与原逻辑一致），scan 失败降级 0。

**Non-Goals**：与 Proposal §5 一致。

---

## Decisions

### D1: C-P2-01 第 3 对冲突的处理

前述 C2 其实暴露 4 处候选：
- A. `/api/article/search` → `/api/article/articles/search`
- B. `/api/article/columns/**`（无）→ 换公开存在端点 `/api/comments/search`
- C. `/api/system/public/**`（无）→ `/api/system/enums/**`
- D. AuthController `/auth/refresh` → `/refresh`

**本 Change 取 A + C + D 作为「C-P2-01 3 对」**（B 项 columns 删除与 comments/search 新增算 1 项合并入 A）。理由：用户明确写「修复 3 对不一致」，严格取 3 条最严重的（含 Auth refresh，因直接影响 Refresh Token 链路 C-P1-03 已交付物可用性）。

### D2: C-P2-02 三步顺序与旁路

严格按用户要求：**白名单判断 → token 有效判断 → 登录态检查**（不可调换），避免先 checkLogin 再白名单。

具体改造：
```
filter() 新流程：
1. OPTIONS → 放行（原逻辑保留）
2. isIgnorePath(path) = true → 走 authenticateLenientWhiteList（新方法）
   ├─ 无 Authorization 头 → chain.filter（原 tryAuthenticateIfPresent 游客分支）
   ├─ 有 Authorization 头 → 用 Mono.fromCallable 尝试 StpUtil.checkLogin()
   │   ├─ 成功（Token 有效）→ 同 validateAndPassThrough 透传 X-Login-Id + 删 Authorization 头
   │   └─ catch NotLoginException（Token 过期/无效）→ chain.filter 放行（仅删除 Authorization 头，不透传 X-Login-Id）
   └─ 其他异常（NonTransientDataAccessException 等）→ log.error + 放行（降级游客，白名单不应因 Redis 挂而 500）
3. isIgnorePath = false → 原 validateAndPassThrough（强校验 401）
```

### D3: C-P2-07 scanKeys 结果解析

RedisOperator.scanKeys 返回 List<String> = 每个 key 的全名（如 `satoken:login:token:xxx-yyy-zzz`）。需从 key 中提取 token 部分：
```java
String tokenPrefix = CacheKeyConstants.SA_TOKEN_LOGIN;
// key = tokenPrefix + {tokenValue}，截取：
String token = key.substring(tokenPrefix.length());
```
再 `StpUtil.getLoginIdByToken(token)` 解析 loginId，后续 distinct().count() 不变（与原逻辑口径对齐）。

**异常处理**：`RedisOperator.scanKeys` 已在内部 catch NonTransientDataAccessException 并 return empty，StatsServiceImpl 不需要也不能再加 catch(Exception|Throwable)。`StpUtil.getLoginIdByToken` 抛 NotLoginException 时 `catch (NotLoginException) → return null`（与原 StatsServiceImpl:92-95 逻辑一致，NotLoginException 属业务过期不是系统级异常，是允许具体 catch 的 Sa-Token 异常，不违反红线 3「不可 catch Exception/Throwable 超类」）。

---

## 三章两拍验收

### 三章（代码断言）

**章 1：application.yml + AuthController 路径对齐**
- yml: 无 `/api/article/search`（无 `/articles` 级），存在 `/api/article/articles/search` + `/api/comments/search` + `/api/system/enums/**`；无 `/api/article/columns/**` 与 `/api/system/public/**`
- AuthController.java:72 `@PostMapping("/refresh")`（无 `/auth` 前缀嵌套）

**章 2：SaAuthWebFilter 三步不可调换顺序**
filter() 内 if 判断顺序严格为：OPTIONS → `isIgnorePath(path)` → authenticateLenient（内部 try token）→ 非白名单才 validateAndPassThrough。代码 review 时通过 if 嵌套顺序可静态验证。

**章 3：StatsServiceImpl KEYS→SCAN 行数对比**
- 原：`List<String> tokens = StpUtil.searchTokenValue("", 0, -1, false);`（1 行）
- 新：注入 RedisOperator final + `redisOperator.scanKeys(SA_TOKEN_LOGIN+"*", 200)` + 遍历 key substring 取 token → 总体 +4 行。原 map 逻辑保留（distinct().count() 一致）

### 两拍 curl（停网关前后对比，要求 404→200）

**前提**：仅启动网关 + auth + system + blog 4 服务，Nacos/Redis/Mongo/MySQL 已就绪（用 docker-compose up）。

**拍 1：3 条白名单 URL curl**
```
curl -s -o /dev/null -w "%{http_code}" http://localhost:8080/api/article/articles/search?keyword=test
  → 修复前 404（白名单错写 /search）→ 修复后 200
curl -s -o /dev/null -w "%{http_code}" http://localhost:8080/api/system/enums
  → 修复前 401（/public/** 未命中 /enums，游客被拦）→ 修复后 200
curl -s -o /dev/null -w "%{http_code}" -X POST http://localhost:8080/api/auth/refresh -H "Content-Type: application/json" -d '{"refreshToken":"dummy"}'
  → 修复前 404（Controller 多一层 /auth）→ 修复后 R<PARAM_ERROR> 业务码（HTTP 200 进入参数校验）
```

**拍 2：过期 Token 白名单放行**
1. 正常登录拿 Token（记为 `$GOOD_TOKEN`），等 2h 过期或调 Redis 删除对应会话键（模拟过期）
2. 访问：
```
curl -s -o /dev/null -w "%{http_code}" http://localhost:8080/api/article/articles/1 -H "Authorization: Bearer $GOOD_TOKEN_AFTER_EXPIRED"
  → 修复前 401（过期误拦）→ 修复后 200（游客放行）
```
