# Design: Nacos 配置化的超级管理员(root)

## Context

现状(动机见 proposal.md):

- `AuthServiceImpl.login()`(spring-cloud-auth/src/main/java/com/xytang/auth/service/impl/AuthServiceImpl.java:59-100)登录流程为:验证码 → 锁定检查 → 查 `sys_user` → Argon2id 校验 → 状态检查 → `doLogin()` 签发会话。`doLogin()`(L152-187)会 `authUserMapper.updateById` 更新登录时间/IP。
- `StpInterfaceImpl`(spring-cloud-common-satoken)是空壳,`getPermissionList`/`getRoleList` 均返回空列表,`loginId` 为用户 ID。
- 常量:`CommonConstants.SUPER_ADMIN_ROLE_CODE = "super_admin"`(common-core);`AuthConstants.SUPER_ADMIN_PERMS = "*:*:*"`(auth 模块,common-satoken 不可访问)。
- Nacos 配置加载:`spring-cloud-auth` 通过 `spring.config.import` 加载 `spring-cloud-auth.yaml`(服务级),用 `@Value` + `@RefreshScope` 或 `@ConfigurationProperties` 读取。
- 约束:`nacos-config` spec 要求敏感凭据外置,本次为学习项目特例豁免超管凭据(见 specs/nacos-config/spec.md)。

## Goals / Non-Goals

**Goals:**
- root 不落库,凭据阅读自 Nacos 服务级配置,登录优先识别;超管拥有全权限;超管用户信息可查询。
- 普通用户登录流程、接口契约、前端零改动。

**Non-Goals:**
- 不实现非超管的真实权限查询(StpInterfaceImpl 非超管仍返回空列表,后续 change 走 Dubbo)。
- 不提供超管注册/改密/禁用接口。
- 不修改网关鉴权(网关无鉴权 Filter,本次不涉及)。

## Decisions

**D1. 超管固定登录 ID = 0**(`CommonConstants.SUPER_ADMIN_ID = 0L`)
- 选择:保留整数 `0L` 作为 root 的 loginId,写入 `StpUtil.login(0L, ...)`。
- 理由:雪花 ID 恒为正大数,`0` 不会与任何 `sys_user.id` 冲突,可安全作为"非库内用户"的保留 ID;`StpInterfaceImpl` 与 `currentUser` 均以该 ID 判超管。
- 替代方案:用 `-1L`(语义"非法")或 UUID 字符串(`StpUtil.getLoginIdAsLong` 会抛转换异常,需改类型),均不如 `0L` 简洁,否决。

**D2. 超管密码明文 `equals` 比对,不走 Argon2id**
- 选择:登录分支中 `superAdmin.getPassword().equals(dto.getPassword())`。
- 理由:凭据明文存 Nacos 是用户明确要求,哈希无意义;`equals` 比对简单直接。
- 注意:`equals` 放左侧避免 NPE(checkstyle EqualsAvoidNull),且比对前先 `StringUtils.hasText` 判空。

**D3. 登录保留验证码 + 锁定检查,仅密码来源切换**
- 选择:超管分支在"验证码校验、锁定检查"之后介入;失败也走 `recordFailure` 计数锁定。
- 理由:用户确认"走完整校验流程",保证超管也受验证码与防爆破保护。

**D4. `doLogin` 对超管跳过 `updateById`、`currentUser` 返回虚拟用户**
- 选择:`doLogin` 内 `if (!SUPER_ADMIN_ID.equals(user.getId()))` 才执行 `updateById`;`currentUser` 对超管 ID 直接构造 `UserInfoVO`(username=root、nickname=超级管理员、roles=[super_admin]、perms=[*:*:*])返回。
- 理由:超管无数据库行,`updateById` 会空更新、`selectById` 返回 null 抛 `UserNotFoundException`。

**D5. 超管权限通配符下沉到 common-core**
- 选择:在 `CommonConstants` 新增 `SUPER_ADMIN_PERMS = "*:*:*"`,`AuthConstants.SUPER_ADMIN_PERMS` 改为引用/保留同值,`StpInterfaceImpl` 用 `CommonConstants` 常量。
- 理由:common-satoken 依赖 common-core 但不依赖 auth,通配符常量必须放公共层;两个模块共用一套常量避免魔法字符串。

**D6. 超管配置默认空,未配置时通道禁用**
- 选择:`SuperAdminProperties` 字段默认 `""`(`@ConfigurationProperties(prefix = "security.super-admin")` + `@RefreshScope`);登录时 `!StringUtils.hasText(username)` 则跳过超管分支。
- 理由:未配置时安全回退普通登录,避免空指针与"默认密码"隐患;真实值在 Nacos 控制台 `spring-cloud-auth.yaml` 填写。

**D7. 超管分支置于查库之前,单点介入**
```
login(LoginDTO dto, ip, ua):
  1. captchaService.verify(dto)          // 不变:验证码
  2. loginRiskService.assertNotLocked()   // 不变:锁定检查
  3. 判断 dto.account == superAdmin.username?
       ├─ 是(root 分支):
       │    StringUtils.hasText(username) 且 password.equals(dto.password)?
       │      ├─ 匹配 → 构造内存 AuthUser(id=0, username=root, nickname=超级管理员,
       │      │          status=STATUS_NORMAL) → loginRiskService.clearFailure → doLogin
       │      └─ 不匹配 → loginRiskService.recordFailure + 抛 AUTH_PASSWORD_ERROR
       └─ 否(普通分支):原逻辑 查库 → Argon2id → 状态 → doLogin   // 不变
```
- 选择:超管判断只插入第 3 步,不重复验证码/锁定逻辑。
- 理由:单点介入最小化改动,避免逻辑分叉失控。

**D8. `StpInterfaceImpl` 按 loginId 判超管**
```
getPermissionList(loginId, loginType):
  if (SUPER_ADMIN_ID.toString().equals(String.valueOf(loginId))) return [SUPER_ADMIN_PERMS]
  return 空列表   // 现状保留,后续 Dubbo
getRoleList(loginId, loginType):
  if (超管) return [SUPER_ADMIN_ROLE_CODE]
  return 空列表
```
- 选择:仅超管走通配符,非超管维持空列表。
- 理由:与 D1 的保留 ID 呼应;不引入 Dubbo 依赖,保持空壳现状。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| [明文密码泄露] → 学习项目特例,spec 已豁免;密码仅写 Nacos server,不提交 git;日志禁止打印密码(auth 红线) | root 密码可随时在 Nacos 控制台修改 |
| [超管密码弱(Abcd1234)被爆破] → 验证码 + 失败锁定保留(auth 自有风控),超管同样受保护 | 如需要可后续换强密码 |
| [遗漏按 userId 查库的其它入口(如 SSO/OAuth2/refresh)] → refresh 用 Redis userId=0 无碍;SSO/OAuth2 若复用 login 方法则自动覆盖,否则仍需排查 | 任务清单含"排查 SSO/OAuth2 登录入口是否需超管分支" |
| [`SUPER_ADMIN_PERMS` 双定义漂移] → 统一以 `CommonConstants` 为准,`AuthConstants` 引用同值并注释指向 | 常量单一数据源 |

## Migration Plan

1. 后端常量先行:`CommonConstants` 新增 `SUPER_ADMIN_ID` / `SUPER_ADMIN_PERMS`。
2. `spring-cloud-auth` 新增 `SuperAdminProperties`,改造 `AuthServiceImpl.login` / `doLogin` / `currentUser`。
3. `spring-cloud-common-satoken` 改造 `StpInterfaceImpl`。
4. 补充 `AuthServiceTest` 超管用例。
5. 验证:`mvn checkstyle:check` + `mvn test -pl spring-cloud-auth -am`;启动服务后在 Nacos 控制台 `spring-cloud-auth.yaml` 写入 `security.super-admin.username=root`、`security.super-admin.password=Abcd1234`,手工验证 root 登录、currentUser、权限通配符。
6. 回滚:`git revert` 对应提交即可;Nacos 配置删除超管两项即禁用超管通道。

## Open Questions

- SSO 模式二 / OAuth2 的登录入口当前是否复用 `AuthServiceImpl.login`?若各自独立实现,需在实现阶段确认是否为其补充超管分支(不影响本 spec 对"账号密码登录"的契约)。