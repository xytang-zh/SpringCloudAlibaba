# Change O2 Tasks: fix-p2-backend-cp2-heavy

## 10 步断点恢复流程

- [x] T1 读 spec.md 对应章节（C-P2-04/05 索引）+ 读 issues-checklist.md 目标行状态
- [x] T2 建 openspec/changes/fix-p2-backend-cp2-heavy 四件套骨架
- [x] T3 openspec validate fix-p2-backend-cp2-heavy --type change 必须 Validated
- [x] T4 探查：LoginRiskServiceImpl / UserServiceImpl 私有常量 / AuthConstants / 网关 yml+pom / AuthServiceImpl refresh 链路（design.md Context）
- [x] T5 写代码：
  - [x] T5.1 【C-P2-04】CacheKeyConstants 新增 LOGIN_FAIL_PREFIX/LOGIN_LOCK_PREFIX
  - [x] T5.2 【C-P2-04】AuthConstants 删除两项定义；LoginRiskServiceImpl 引用 CacheKeyConstants + 全量迁移 RedisOperator（increment/set(Duration)/delete）
  - [x] T5.3 【C-P2-04】UserServiceImpl 私有常量删除 → CacheKeyConstants 引用（2 处 delete 调用点）
  - [x] T5.4 【C-P2-05】gateway pom 新增 data-redis-reactive + reactor-resilience4j（BOM 管版本，不写 version）
  - [x] T5.5 【C-P2-05】gateway application.yml：httpclient 超时 3000ms/PT5S + spring.codec 5MB + RequestRateLimiter（写路由 60/120）+ CircuitBreaker（读路由）+ fallbackUri
  - [x] T5.6 【C-P2-05】新建 UserKeyResolver（X-Login-Id 优先，游客 IP）+ FallbackController（R 包装 503）
  - [x] T5.7 【C-P2-12】核查证据收集（getAndDelete + 三链路 cleanup）——无代码改动
- [x] T6 红线自检：新增代码 grep @Autowired / throw new RuntimeException / catch (Exception 全 0；pom 无裸版本号
- [x] T7 质量门禁：`mvn -pl spring-cloud-gateway,spring-cloud-auth,spring-cloud-services/spring-cloud-system,spring-cloud-common/spring-cloud-common-core,spring-cloud-common/spring-cloud-common-redis -am compile -DskipTests checkstyle:check -q` → 0 violation
- [x] T8 验收：三章静态断言（grep 7 项）+ 两拍 curl（限流 429 / 413 / 熔断 503）
- [x] T9 Git 双提交：主代码 commit f65dbed → checklist 回写（C-P2-04/05 ✅ + C-P2-12 加行 ✅ 核查）→ docs commit 5093229
- [x] T10 输出交付报告：commit pair (f65dbed, 5093229) / 8 文件（2 新建）/ 新增依赖 2 个（BOM 管版本）/ 失败项 []

## 跨 Agent 断点恢复

1. openspec status 看 tasks 未勾项（从最小 T 序号继续）
2. 代码未完成 → T5.x 对应子项；已完成 → T9 双提交
3. C-P2-12 无代码，别误改 AuthServiceImpl
4. 限流/熔断验收需 4 服务 + Redis 全启动，若环境不可用记录「待验」不阻塞提交