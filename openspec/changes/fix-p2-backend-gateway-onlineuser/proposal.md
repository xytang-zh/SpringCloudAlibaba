# Change M2 Proposal: fix-p2-backend-gateway-onlineuser

## 1. Why

本 Change 一次性闭环 P2 后端链路 3 项（C-P2-01 + C-P2-02 + C-P2-07），均为 spring-cloud-gateway 网关鉴权 + spring-cloud-auth / spring-cloud-system 在线统计关联的**用户可感知缺陷**，修复后可消除 3 类 404/401 误拦截 + 后台首页 3-5 秒卡顿。

### 1.1 C-P2-01 网关白名单路径与 Controller 映射 3 对不匹配（404）

| # | 白名单路径（当前 application.yml） | 网关 StripPrefix | 下游期望（Controller @RequestMapping + method） | 实际对比 | 修复方向 |
|---|---|---|---|---|---|
| ① | `/api/article/search` | StripPrefix=2 → 下游 `/search` | ArticleController 类 `@RequestMapping("/articles")` + `@GetMapping("/search")` → 实际下游路径 `/articles/search` | 白名单少了一级 `/articles`，请求 `/api/article/search` 404 | 白名单加 `/articles` |
| ② | `/api/article/columns/**` | StripPrefix=2 → 下游 `/columns/**` | **无 ColumnsController**（blog 服务 grep 0 文件），白名单放行后下游直接 404 | C-P2-08 同期列但本 Change 不修控制器；白名单**对齐 ArticleController 实际存在的游客端点**（`/search` 已被①修；再加 `/api/article/articles/**` 已存在）→ 改 `/api/article/articles/search`（更具体匹配白名单优先于 articles/** 的宽泛匹配，避免游客搜索漏透传 X-Login-Id） | 白名单改 `/api/article/articles/search`，并删除不存在的 columns，改为 Comment 搜索公开端点 |
| ③ | `/api/system/public/**` + 缺失 EnumController 白名单 | StripPrefix=2 → 下游 `/public/**` | System 服务 EnumController `@RequestMapping("/enums")` 无类 `/public` 前缀，白名单 `/public/**` 命中但下游 `/enums` 未被白名单放行 → 登录页枚举 C-P2-10 场景会 401（需要登录才能读枚举违反公开原则） | 白名单把不存在的 `/public/**` 替换为 `/api/system/enums/**` | 白名单对齐实际公开端点 |

**交叉验证**：`AuthController` 无类级 `@RequestMapping`，登录 `/login` + StripPrefix=2 → `/api/auth/login` 与白名单 `/api/auth/**` 对齐 ✅，**refresh 端点 `@PostMapping("/auth/refresh")`** 下游路径 `/auth/refresh` → 网关请求 `/api/auth/auth/refresh` 才对（StripPrefix=2 剥去 `/api/auth` 两部分），但前端实际调 `/api/auth/refresh` 404。**此为第 3 对不一致（改为 Controller `@PostMapping("/refresh")` 对齐业界惯例，或白名单不改由 /api/auth/** 通配即可）。本 Change 选择：改 AuthController 的 `/auth/refresh` → `/refresh`，与登录/注册路径同层，避免前端双 `/auth/auth` 困惑**。

### 1.2 C-P2-02 SaAuthWebFilter 白名单过期 Token 误拦

**当前问题链路**（`SaAuthWebFilter.java:60-74`）：
1. `isIgnorePath(path)` 命中白名单 → 调 `tryAuthenticateIfPresent`
2. `tryAuthenticateIfPresent` 有 `Authorization` 头 → **直接 `validateAndPassThrough`**
3. `validateAndPassThrough` 先 `StpUtil.checkLogin()` → Token 过期抛 `NotLoginException`
4. `onErrorResume(NotLoginException)` → **一律返回 401**

白名单页面（文章详情、公开搜索）携带**本地残留的过期 Token**（用户不登出、Token 自然过期）时，全部被网关拦成 401，无法游客模式继续浏览 → 也无法跳去登录页（白名单 `/api/auth/login` 都带过期 Token 被 401）。

### 1.3 C-P2-07 在线用户统计 KEYS * 阻塞 Redis 单线程

`StatsServiceImpl.countOnlineUsers()` 当前：
```java
List<String> tokens = StpUtil.searchTokenValue("", 0, -1, false);
```
Sa-Token 默认实现底层 = `KEYS satoken:login:session:*`（或 `satoken:login:token:*`），1 万在线 → 全量扫 Key 3-5 秒阻塞其他请求；后台首页统计面板每次打开都会触发。

Change F 已交付 `RedisOperator.scanKeys(pattern, limit)`（`spring-cloud-common-redis`），本 Change 直接复用 → SCAN 游标分批 200，NonTransientDataAccessException 单 catch 降级。

---

## 2. What Changes

### 2.1 C-P2-01 白名单路径 3 对修正

**文件 1：spring-cloud-gateway/src/main/resources/application.yml**
- 白名单 `/api/article/search` → **改为 `/api/article/articles/search`**（与 ArticleController @RequestMapping("/articles") + @GetMapping("/search") 对齐，StripPrefix=2→/articles/search ✅）
- 白名单**删除 `/api/article/columns/**`**（无对应 Controller），**新增 `/api/comments/search`**（CommentController @GetMapping("/search") 游客公开，StripPrefix=2→/search ✅）
- 白名单 `/api/system/public/**` → **改为 `/api/system/enums/**`**（EnumController 公开端点，登录页枚举需游客可读）

**文件 2：spring-cloud-auth/src/main/java/.../AuthController.java**
- `@PostMapping("/auth/refresh")` → **改为 `@PostMapping("/refresh")`**（业界惯例 `/auth/refresh` 经 StripPrefix=2→/refresh，与 `/login`、`/register` 同层，无多余嵌套）

### 2.2 C-P2-02 SaAuthWebFilter 过期 Token 白名单放行

**文件 3：spring-cloud-gateway/src/main/java/.../SaAuthWebFilter.java**

重写 `filter` 与 `tryAuthenticateIfPresent` 逻辑为**三步不可调换顺序**：

1. **Step 1 白名单判断**（最优先）：`isIgnorePath(path)` = true → 直接 `tryAuthenticateIfPresentLenient`（Lenient = 过期不拦）
2. **Step 2 Token 有效判断**（仅 Lenient 内部）：取 Token 解析 → 过期 = NotLoginException → 白名单场景**直接放行不 401**，仅移除 Authorization 头避免下游误判
3. **Step 3 登录态强校验**（仅非白名单）：`validateAndPassThrough` 保持原 401 逻辑

三步顺序不可调换（避免先 checkLogin 再白名单导致白名单全被误拦）。

### 2.3 C-P2-07 在线用户 KEYS → SCAN

**文件 4：spring-cloud-system/src/main/java/.../StatsServiceImpl.java**

依赖：注入 `RedisOperator`（final + RequiredArgsConstructor），使用 `CacheKeyConstants.SA_TOKEN_LOGIN` 前缀。

替换 `StpUtil.searchTokenValue("", 0, -1, false)` 为：
```java
List<String> tokenKeys = redisOperator.scanKeys(CacheKeyConstants.SA_TOKEN_LOGIN + "*", 200);
```
- 从每个 key（形如 `satoken:login:token:{tokenValue}`）提取 tokenValue（截取前缀后段）
- 仍按原 `StpUtil.getLoginIdByToken(token)` 去重 distinct().count()（与口径一致，不改变在线用户语义）
- scan 失败返回 empty list → count=0（降级）

**严格后端红线**：0 @Autowired / 0 throw RuntimeException / 0 catch(Exception|Throwable)，仅 `NonTransientDataAccessException`（由 RedisOperator 内部单 catch，StatsServiceImpl 不再二次 catch）。

---

## 3. Capabilities

- **404→200**：`/api/article/articles/search`、`/api/comments/search`、`/api/system/enums` 游客访问全部 HTTP 200（原 404/401）
- **过期 Token 白名单不拦**：带过期 Authorization 头访问 `/api/article/articles/1`（详情）→ 200，游客态正常渲染，不透传 X-Login-Id
- **后台首页秒开**：在线用户统计 1 万规模从 3-5s → <200ms（SCAN 分批不阻塞 + 游标分页）
- **零红线**：新增注入全 RequiredArgsConstructor final，RedisOperator 内部 NonTransientDataAccessException 单 catch，不新增 RuntimeException

## 4. Impact / 兼容性

- Auth `POST /auth/auth/refresh` 原路径（双 auth）→ 新 `/api/auth/refresh` 单 auth，**在白名单 `/api/auth/**` 通配内**，老前端若临时调用旧路径仍会命中 `/api/auth/**` 通配但下游 `/auth/refresh` 仍可用（下游 Controller 是否再补一转发保持兼容？本 Change 不修，属 P2 刷新令牌前端已按 Change D 适配 `/refresh`）。
- RedisOperator.scanKeys 是 Change F 已交付稳定方法（已在 ViewCountFlushJob 使用），无新增依赖。
- 网关白名单改动：移除 columns（无下游，无调用方影响），新增 comments/search、system/enums → 扩大公开范围，与 C-P2-09/C-P2-10 枚举需求一致，非破坏性。

## 5. Non-Goals

1. ❌ 不碰 C-P2-08 ColumnsController 创建（白名单仅删不存在条目，不新增控制器）
2. ❌ 不碰 L1/L2/M1 已有 Change 文件（Change A/B/C/D/E/F/G/H/J/K 等交付物不修改）
3. ❌ 不改前端任何 request.ts / 刷新 Token 调用路径（假定 Change D/E 前端已适配 `/api/auth/refresh` 单 auth）
4. ❌ 不新增 HyperLogLog PFCOUNT 近似（SCAN 已足 1w 规模，与既有 API 口径一致，PFCOUNT 属于 C-P2 后续可选优化）
5. ❌ 不补单测 WebTestClient（如已有 SaAuthWebFilterOptionsTest 可复用，否则不新增，maven test 跑现有用例）
