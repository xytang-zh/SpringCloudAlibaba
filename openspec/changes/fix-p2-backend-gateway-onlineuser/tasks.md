# Change M2 Tasks: fix-p2-backend-gateway-onlineuser

## 待办事项

- [x] T1: 创建 M2 Change 四件套骨架 .openspec.yaml + proposal/design/tasks
- [x] T2: 更新 issues-checklist.md 三行 C-P2-01/02/07 状态 ⏳ → 🔄 处理中，认领人=Trae
- [ ] T3: 【C-P2-01】spring-cloud-gateway/application.yml 白名单改 3 处：
        ① /api/article/search → /api/article/articles/search
        ② 删除 /api/article/columns/**，新增 /api/comments/search
        ③ /api/system/public/** → /api/system/enums/**
- [ ] T4: 【C-P2-01】AuthController @PostMapping("/auth/refresh") → @PostMapping("/refresh")（与 /login /register 同层，无多余嵌套）
- [ ] T5: 【C-P2-02】SaAuthWebFilter.filter 三步顺序重构：
        新增 authenticateLenientWhiteList 方法（白名单 Token 过期也放行），
        顺序=OPTIONS→isIgnorePath(lenient)→non-whitelist(validate)
- [ ] T6: 【C-P2-07】StatsServiceImpl:
        (a) 注入 RedisOperator final + import CacheKeyConstants.SA_TOKEN_LOGIN
        (b) StpUtil.searchTokenValue("",0,-1,false) 整块换 redisOperator.scanKeys(prefix+"*", 200)
        (c) 从 key（satoken:login:token:{token}）substring 取 tokenValue
        (d) 保留原 getLoginIdByToken + NotLoginException catch(null) + distinct().count()
- [ ] T7: 质量门禁 compile：
        mvn -pl spring-cloud-gateway,spring-cloud-auth,spring-cloud-common/spring-cloud-common-satoken,spring-cloud-services/spring-cloud-system -am compile -DskipTests
- [ ] T8: 质量门禁 checkstyle：
        mvn -pl spring-cloud-gateway,spring-cloud-auth,spring-cloud-common/spring-cloud-common-satoken,spring-cloud-services/spring-cloud-system -am checkstyle:check -q
- [ ] T9: 若存在网关 WebTestClient（如 SaAuthWebFilterOptionsTest）则 mvn test 跑对应模块
- [ ] T10: Git 主代码 commit（首行规范）：
        fix(backend): [C-P2-01+C-P2-02+C-P2-07] 网关白名单路径修正3对+过期Token白名单不拦+在线用户SCAN非KEYS
- [ ] T11: issues-checklist.md 回写：
        C-P2-01 实际工时 0.5d ✅ + C-P2-02 0.3d ✅ + C-P2-07 0.3d ✅，
        填 commit hash + 解决版本=fix-p2-backend-gateway-onlineuser
- [ ] T12: Git docs 提交（回写 checklist 文档 commit）

## 跨 Agent 断点恢复（8 步）

1. git log -1 → HEAD 是主代码还是 docs
2. openspec status 看 tasks 未勾项
3. 读 checklist C-P2-01/02/07 三行当前状态
4. 若 T3-T6 未开始，从 application.yml 白名单改起（T3）
5. 每改一个文件单独 run mvn compile -pl xxx -am（避免错误积压）
6. 更新 tasks.md 的 - [ ] → - [x]
7. 门禁 T7/T8 一次过，若失败先修单文件错误，不要强行 commit
8. 提交顺序 = 主代码（T10）→ 填 commit hash 到 checklist → docs 提交（T12）
