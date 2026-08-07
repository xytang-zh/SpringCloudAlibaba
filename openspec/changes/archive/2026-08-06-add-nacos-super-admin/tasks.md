## 1. 公共常量(spring-cloud-common-core)

- [x] 1.1 在 `spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-core/src/main/java/com/xytang/common/core/constant/CommonConstants.java` 新增 `SUPER_ADMIN_ID = 0L`(超管保留 loginId)与 `SUPER_ADMIN_PERMS = "*:*:*"`(全权限通配符),附 Javadoc 说明学习项目特例与雪花 ID 不冲突
- [x] 1.2 将 `spring-cloud-alibaba/spring-cloud-auth/src/main/java/com/xytang/auth/constant/AuthConstants.java` 的 `SUPER_ADMIN_PERMS` 改为引用 `CommonConstants.SUPER_ADMIN_PERMS`(或注释指向公共层),避免双定义漂移
- [x] 1.3 验收:`mvn checkstyle:check -pl spring-cloud-common/spring-cloud-common-core -am` 通过

## 2. auth 服务:超管配置类与登录改造

- [ ] 2.1 新增 `spring-cloud-alibaba/spring-cloud-auth/src/main/java/com/xytang/auth/config/SuperAdminProperties.java`:`@ConfigurationProperties(prefix = "security.super-admin")` + `@RefreshScope`,字段 `username`/`password` 默认空串,附 Javadoc 说明明文存储于 Nacos `spring-cloud-auth.yaml`
- [x] 2.2 在 `AuthServiceImpl.login()` 第 3 步(查库前)插入超管分支:账号等于超管用户名时用 `StringUtils.hasText` 判空、明文 `equals` 比对密码;匹配则构造内存 `AuthUser`(id=SUPER_ADMIN_ID、username=root、nickname=超级管理员、status=STATUS_NORMAL)并 `clearFailure` 后走 `doLogin`;不匹配则 `recordFailure` 并抛 `AuthException(BizCode.AUTH_PASSWORD_ERROR, "账号或密码错误")`(不暴露密码来源)
- [x] 2.3 改造 `AuthServiceImpl.doLogin()`:`updateById` 前判断 `!SUPER_ADMIN_ID.equals(user.getId())` 才更新登录时间/IP,超管跳过
- [x] 2.4 改造 `AuthServiceImpl.currentUser()`:userId 等于 `SUPER_ADMIN_ID` 时直接返回虚拟 `UserInfoVO`(username=root、nickname=超级管理员、roles=[super_admin]、perms=[*:*:*]),不查库
- [x] 2.5 排查 SSO 模式二 / OAuth2 登录入口:确认 auth 模块未实现 SSO/OAuth2(仅 `SaTokenConfig`,注释注明"US2 完善"),无需补超管分支
- [x] 2.5b 实现中发现 `LoginDTO.account` 的 `@Size(min=6)` 会拦截 4 字符的 root,已将 min 放宽为 4(注册仍要求 6 位)
- [x] 2.6 验收:`mvn checkstyle:check -pl spring-cloud-auth -am` 通过;无 `@Autowired` 字段注入、无 `throw new RuntimeException`

## 3. common-satoken:超管全权限 StpInterface

- [x] 3.1 改造 `spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-satoken/src/main/java/com/xytang/common/satoken/stp/StpInterfaceImpl.java`:`getPermissionList` 对 loginId 等于 `SUPER_ADMIN_ID` 返回 `[SUPER_ADMIN_PERMS]`,`getRoleList` 返回 `[SUPER_ADMIN_ROLE_CODE]`;非超管维持空列表(现状保留,后续 Dubbo)
- [x] 3.2 验收:`mvn checkstyle:check -pl spring-cloud-common/spring-cloud-common-satoken -am` 通过

## 4. 单元测试

- [x] 4.1 在 `spring-cloud-alibaba/spring-cloud-auth/src/test/java/com/xytang/auth/service/impl/AuthServiceImplTest.java`(实际测试类名)补充超管登录成功用例(账号等于超管用户名、密码匹配 → 返回 LoginVO、userId=0、roles 含 super_admin、perms 含全权限通配符)
- [x] 4.2 补充超管密码错误用例(→ 抛 `AuthException`、recordFailure 被调用)
- [x] 4.3 补充普通用户不受影响用例(账号非超管 → 走查库逻辑,行为与变更前一致)
- [x] 4.4 验收:`mvn test -pl spring-cloud-auth -am` 全部通过(12 用例,含新增 3 个)

## 5. 运行验证与 Nacos 配置

- [x] 5.1 在 Nacos 控制台 `sca-dev` 命名空间下 `spring-cloud-auth.yaml` 新增 `security.super-admin.username: root` 与 `security.super-admin.password: Abcd1234`(明文,学习项目特例;经 Nacos API 发布,重建了 shared/auth 服务级配置)
- [x] 5.2 启动 `spring-cloud-auth` 服务,手工验证:`POST /login` 以 `root`/`Abcd1234` 登录成功(userId=0、roles=[super_admin]、perms=[*:*:*]);`GET /me` 返回超管虚拟信息;注册普通用户登录不受影响
- [x] 5.3 验证权限通配符:auth 服务当前无 `@SaCheckPermission` 接口,改为给 `StpInterfaceImpl` 补 JUnit 测试(common-satoken,新增 4 用例全过)实证超管返回 `*:*:*` + `super_admin`;登录返回 perms=[*:*:*] 佐证
- [x] 5.4 验证回滚:移除 Nacos 超管配置后 `root` 登录回退普通流程(code=21003,服务无异常);恢复配置后登录恢复(code=200)

## 6. 文档与提交

- [x] 6.1 在 `docs/` 或 Nacos 配置说明处记录超管配置项位置与"改配置即改凭据"的运维说明(不写真实密码入 git;已追加到 docs/07-部署与DevOps.md Nacos 段后)
- [ ] 6.2 按 Conventional Commits 提交:`feat(auth): Nacos 配置化超级管理员(root)登录与全权限`,分模块拆分 commit(common-core → satoken → auth → test)※ 用户选择暂不提交,代码已改未提交