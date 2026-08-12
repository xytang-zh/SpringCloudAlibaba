# Dubbo 全局统一 version — 实施任务

## 1. 新建 DubboConstant 常量类

- [ ] 1.1 在 `spring-cloud-common-core` 的 `com.xytang.common.core.constant` 包下新建 `DubboConstant.java`，定义：
  - `V1 = "1.0.0"`（当前全线版本）
  - `DEFAULT_TIMEOUT = 3000`（毫秒，对齐 Change G 模板）
  - `DEFAULT_RETRIES_WRITE = 0`（写接口默认不重试，防重复提交）
  - `DEFAULT_RETRIES_READ = 2`（读接口可重试 2 次，留待未来读场景使用）
  - 验收：`javap -c DubboConstant.class` 确认 4 个常量均为 `static final`

## 2. Provider 端 4 处统一 version

- [ ] 2.1 `SocialRpcServiceImpl.java:18` → `@DubboService(version = DubboConstant.V1)`
- [ ] 2.2 `NotificationRpcServiceImpl.java:16` → `@DubboService(version = DubboConstant.V1)`
- [ ] 2.3 `ArticleStatsRpcServiceImpl.java:18` → `@DubboService(version = DubboConstant.V1)`
- [ ] 2.4 `UserRpcServiceImpl.java:22`（常量化）→ 原 `@DubboService(version = "1.0.0")` 改为 `@DubboService(version = DubboConstant.V1)`，并加 import
  - 验收：`grep -rn "@DubboService" spring-cloud-alibaba --include=*.java | grep -v "version ="` 结果为 0 行

## 3. Consumer 端 5 处统一四件套

- [ ] 3.1 `NotificationServiceImpl.java:51` → `@DubboReference(version = DubboConstant.V1, check = false, timeout = DubboConstant.DEFAULT_TIMEOUT, retries = DubboConstant.DEFAULT_RETRIES_WRITE)`
- [ ] 3.2 `FollowServiceImpl.java:56` → `@DubboReference(version = DubboConstant.V1, check = false, timeout = DubboConstant.DEFAULT_TIMEOUT, retries = DubboConstant.DEFAULT_RETRIES_WRITE)`
- [ ] 3.3 `StatsServiceImpl.java:47` → 原 `@DubboReference(check = false, timeout = 3000)` 补 version + retries，且 time/retries 常量化
- [ ] 3.4 `StpInterfaceImpl.java:40`（常量化）→ 原 `version = "1.0.0", timeout = 3000` 改为引用 DubboConstant
- [ ] 3.5 `AuthServiceImpl.java:62`（常量化）→ 原 `version = "1.0.0", timeout = 3000` 改为引用 DubboConstant
  - 验收：`grep -rn "@DubboReference" spring-cloud-alibaba --include=*.java | grep -v "version ="` 结果为 0 行；grep 无裸 `"1.0.0"`（除 DubboConstant 定义处与注释外）

## 4. 质量门禁：编译 + checkstyle

- [ ] 4.1 执行：`cd spring-cloud-alibaba ; mvn -pl spring-cloud-auth,spring-cloud-gateway,spring-cloud-services/spring-cloud-system,spring-cloud-services/spring-cloud-blog,spring-cloud-services/spring-cloud-monitor,spring-cloud-common/spring-cloud-common-core,spring-cloud-common/spring-cloud-common-satoken,spring-cloud-common/spring-cloud-common-dubbo -am compile -DskipTests checkstyle:check -q`
  - 验收：exit 0，无 checkstyle 违规与编译错误

## 5. 单元测试

- [ ] 5.1 执行各 Dubbo 相关模块测试：
  - `mvn -pl spring-cloud-common/spring-cloud-common-satoken test`
  - `mvn -pl spring-cloud-services/spring-cloud-system test`
  - 验收：全部测试通过

## 6. Git 双提交 + 回写 checklist

- [ ] 6.1 主代码提交：`refactor(dubbo): [C-P2-03] 全局 @DubboService/Reference 统一 version=1.0.0 常量 + check=false timeout=3000`
- [ ] 6.2 回写 issues-checklist.md C-P2-03 行：状态 = ✅ 已修复待验，实际工时 = ~0.3d，认领人 = Trae，关联 Commit = {hash}，解决版本 = fix-p2-backend-dubbo-uniform-version
- [ ] 6.3 回写提交：`docs(checklist): [C-P2-03] Dubbo version 统一修复闭环，关联 commit {hash}`
