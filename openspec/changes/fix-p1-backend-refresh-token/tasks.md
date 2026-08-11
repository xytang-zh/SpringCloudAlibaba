# Change D Tasks: fix-p1-backend-refresh-token

> 预计 1d = 8h。Blocked：否。前置：Change A/B/C 已在 main 分支。关联：B-P0-03（前端 Token 刷新）→Change E 承接。

## 任务清单（30

1. ✅ d1 创建 .openspec.yaml（schema、created、goal、skip_specs、description）
2. ⏳ d2 读 C-P1-03 spec 原文 + 查 refreshToken 生成位置，写 proposal/design/三件套（本文件）
3. ⏳ d3 openspec validate / status / instructions apply 拉红线约束
4. ⏳ d4 AuthConstants 新增 `USER_REFRESH_TOKENS_PREFIX` 常量
5. ⏳ d5 新建 `RefreshTokenDTO.java`（@NotBlank refreshToken）
6. ⏳ d6 AuthService.java 接口新增 `refreshToken(refreshToken, ip, userAgent)` 方法签名 + Javadoc
7. ⏳ d7 AuthServiceImpl#refreshToken：getAndDelete 原子 + AuthUser 状态校验 + roleCodes 查询 + doLogin() 签发新
8. ⏳ d8 doLogin 改造：sadd 反向映射 Set（新增参数是否必要时 expire 续期 7d）
9. ⏳ d9 logout 改造：取反向映射 Set sMembers → 批量 del → 再 del Set 本身
10. ⏳ d10 updatePassword 改造：同 logout 批量清 refresh
11. ⏳ d11 kickout(userId) 改造：反向映射 Set 批量清 refresh
12. ⏳ d12 AuthController.java 新增 POST /auth/refresh 端点 + @Operation + @OperationLog(AUTH_REFRESH) + 操作日志（AUTH_REFRESH）
13. ⏳ d13 网关白名单检查：/auth/refresh 在 /auth/** 内确认无配置无
14. ⏳ d14 checkstyle：拆 catch (Exception) → RedisSystemException + NonTransientDataAccessException
15. ⏳ d15 @param Javadoc 参数注释规范（Change B checkstyle 模板）
16. ⏳ d16 mvn -pl spring-cloud-auth -am compile → 编译
17. ⏳ d17 mvn -pl spring-cloud-auth -am checkstyle:check → 0 违规 0
18. ⏳ d18 mvn test（auth 模块单元测试，无单测跳过后端 6/6）
19. ⏳ d19 Git 主提交：主代码规范 commit
20. ⏳ d20 checklist 回写 C-P1-03 ✅，B-P0-03 ⏸️⏳ ⏳ 待处理（解除 Blocked）
21. ⏳ d21 Git docs 回写提交

## 10 步跨 AI 断点恢复工作流（四件套 × tasks/proposal/design）

1. 确认 openspec status --change fix-p1-backend-refresh-token → 进度 n/N
2. git log -n 3 → 如果有 WIP 提交 → cherry-pick 或 reset --soft
3. grep 项目 project-audit-issues issues-checklist.md 看 C-P1-03 状态
4. 找断点位置：最后一次 TODO 在 tasks.md 勾选进度
5. Read 最后变动文件：AuthServiceImpl/AuthController/AuthService/RefreshTokenDTO/AuthConstants
6. 决定下一步继续补全哪个部分（WIP commit 在 commit 恢复）
7. 先跑 mvn compile + checkstyle 确认质量
8. 更新 issues-checklist.md 真实 commit hash
9. Git 规范化提交（主 + docs 回写
10. openspec instructions apply --change fix-p1-backend-refresh-token
