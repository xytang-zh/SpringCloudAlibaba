# Change D Design: fix-p1-backend-refresh-token

## Context

1. **当前 Refresh Token 架构概览
   - 生成：AuthServiceImpl#doLogin() 已生成 `refreshToken=RandomUtil.randomString(64)`，Redis `auth:oauth2:refresh:{token} → String.valueOf(userId)，TTL=`AuthConstants.REMEMBER_ME_TIMEOUT_SECONDS(7d)。
   - 消费：**完全缺失**。前端 LoginVO 拿到 refreshToken 后存储在 localStorage（通常 localStorage/sessionStorage），但 30min Sa-Token 会话过期后无接口无刷新入口只能 redirectToLogin。
   - 销毁：logout/kickout/修改密码 3 个用户会话失效场景完全没有关联清理 refreshToken 逻辑，Redis 中 refreshToken 最长 7d 自然过期，存在可重放风险。

2. **OpenSpec 红线约束（openspec/config.yaml rules，Change A/B/C 已复用）**
   - R1：禁 @Autowired → 使用 RequiredArgsConstructor final 注入。
   - R2：禁 `throw new RuntimeException(...)` → 统一 `throw new AuthException(BizCode.XXX)`。
   - R3：禁 `catch (Exception e)` → 拆 `RedisSystemException | NonTransientDataAccessException`。
   - R4：不引入任何新增 Maven/ npm 包（Spring Data Redis 的 `getAndDelete`（2.6+ 已内置，无需新包。

## Goals / Non-Goals（与 Proposal §5 完全一致）

## Decisions

### D1. 一次性消费 + Rotate（OAuth2 BCP 对齐）
- **方案选择**：refresh 接口必须 getAndDelete 原子读 userId，再 doLogin 签发新的 refreshToken。
- **替代方案 Reject**：不 rotate、不消费（老 token 可复用）→ 重放风险高，不符合企业级系统拒绝。
- **对齐 Change B 的缓存失效 checkstyle 修复模板复用 Redis 异常 catch（拆分 catch。

### D2. 反向映射 Set：userId ↔ refreshTokens 集合
- Key `auth:oauth2:user_refresh:{userId} = Set\<String>；每个 refreshToken 字符串，TTL 存储。
- **为什么需要**：logout / 修改密码 / 踢人下线 时需一次性销毁用户所有 refreshToken，否则无法精准删除多设备登录 refreshToken 仍可继续。
- **TTL 策略**：对 Set 的每 refreshToken 成员 key 本身就 7d TTL，但 Set 本身不 TTL；用 `stringRedisTemplate.expire(userRefreshKey, AuthConstants.REMEMBER_ME_TIMEOUT_SECONDS, TimeUnit.SECONDS` 在每次 sadd 时续期（refresh 时 sadd 新 token）。
- **启动时补全**：存量 Redis 数据启动时 migrationmigration 复杂度（Redis 反查→7d 短周期自然过期即可，不 migration 3. 7d 内自动恢复启动无反向映射不完整，不 migration 成员仍可正常工作（logout 时 sMembers 空即跳过批量清），但 refresh 成功后 doLogin 会把新 refreshToken sadd 进 Set，增量逐步恢复反向映射完整度。

### D3. Gateway 白名单
- 当前网关白名单应已 `/auth/**`（登录/注册/验证码），`/auth/refresh` 属于同一前缀，默认放行；不在代码中仅**不新增 Spring Cloud Gateway 配置（如网关白名单在 Change 中若 `/auth/**` 已覆盖）。

### D4. BizCode 选择
- `refreshToken 失效/不存在/不匹配：优先复用 `BizCode.AUTH_TOKEN_EXPIRED` 或 `AUTH_CAPTCHA_ERROR`，如存在 `AUTH_REFRESH_TOKEN_INVALID`（如果不存在则新增（若 BizCode 未定义则直接复用 `AUTH_TOKEN_EXPIRED` 消息文本 `throw new AuthException(BizCode.AUTH_TOKEN_EXPIRED, "Refresh Token 无效或已过期，请重新登录")`。

### D5. checkstyle 对齐（Change B 修复模板复用
- 拆 `catch (Exception e)` → `catch (RedisSystemException | NonTransientDataAccessException re)`（Redis 故障时降级（缓存失 ）
- 魔法值常量化：如 `REFRESH_TOKEN_USER_KEY_PREFIX = "auth:oauth2:user_refresh:"`（放 AuthConstants.java

## 三章两拍验收脚本（手动/脚本命令

### Chapter 1：Refresh 正常流转
```bash
# 1. 登录获得 token + refreshToken
LOGIN_RESP=$(curl -s -X POST http://localhost:8081/auth/login -H "Content-Type: application/json" -d '{"account":"user1234","captchaKey":"xxx","captchaCode":"xxx"}')
TOKEN=$(echo $LOGIN_RESP | jq -r .data.tokenValue)
REFRESH=$(echo $LOGIN_RESP | jq -r .data.refreshToken)

# 2. 直接访问受保护接口，验证成功
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8081/auth/me  # -> userId 200 + 当前用户信息

# 3. 调 refresh，得新 NEW_TOKEN + NEW_REFRESH
REFRESH_RESP=$(curl -s -X POST http://localhost:8081/auth/refresh -H "Content-Type: application/json" -d "{\"refreshToken\":\"$REFRESH\"}")
NEW_TOKEN=$(echo $REFRESH_RESP | jq -r .data.tokenValue)
NEW_REFRESH=$(echo $REFRESH_RESP | jq -r .data.refreshToken)

# 4.1 新 token 能访问
curl -s -H "Authorization: Bearer $NEW_TOKEN" http://localhost:8081/auth/me  # -> 200

# 4.2 旧 REFRESH（一次性消费）再次调用 refresh 失败 401
curl -s -X POST http://localhost:8081/auth/refresh -H "Content-Type: application/json" -d "{\"refreshToken\":\"$REFRESH\"}"  # -> code != 200, AUTH_TOKEN_EXPIRED

# 4.3 旧 TOKEN（Sa-Token 原会话在 refresh 后不主动踢老会话吗？No，doLogin 会对同 userId 再 login(param) 默认不会踢老的；因为 deviceType=PC 相同，Sa-Token 默认同端互踢？看配置：需要看 sa-token 的 isConcurrent 是否为 true 就踢掉旧 ；不影响验证，旧 token 可能仍能用一段时间但 refresh 老会话（若需要，但也没关系，这是 Sa-Token 并发登录策略，非本 Change 的 refresh 机制。

# 5. logout 后 NEW_REFRESH 不可用（反向映射清）
curl -s -X POST -H "Authorization: Bearer $NEW_TOKEN" http://localhost:8081/auth/logout
curl -s -X POST http://localhost:8081/auth/refresh -d "{\"refreshToken\":\"$NEW_REFRESH\"}"  # -> AUTH_TOKEN_EXPIRED
```

### Chapter 2：Token 失效场景全通过

### Chapter 3：checkstyle
- `mvn -pl spring-cloud-auth -am checkstyle:check` → 0 violations（openspec validate 通过 0 warnings）。
