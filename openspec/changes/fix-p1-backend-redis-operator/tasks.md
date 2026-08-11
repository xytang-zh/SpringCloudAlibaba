# Change F Tasks: fix-p1-backend-redis-operator

## 待办事项

- [x] T1: 创建 Change F 四件套骨架：.openspec.yaml + proposal/design/tasks
- [x] T2: Proposal.md 5 章（Why/What Changes/Capabilities/Impact/Non-Goals）完成
- [x] T3: Design.md Context 4 条 + Goals/Non-Goals + D1~D4 决策 + 三章两拍验收脚本
- [ ] T4: openspec validate --changes fix-p1-backend-redis-operator 校验通过
- [ ] T5: common-core util 包新增 RedisOperator.java（@Component，@RequiredArgsConstructor final；String ops/Set ops/delete/expire/increment/decrement/hasKey/getAndDelete/set Duration/TimeUnit/scanKeys 全覆盖）
- [ ] T6: StpInterfaceImpl → 注入 RedisOperator final；L103 get → redisOperator.get；L118 set → redisOperator.set( Duration )
- [ ] T7: NotificationServiceImpl → 注入 RedisOperator final；L84 increment / L95 get / L102 set / L159 decrement-L161 set / L178 delete 6 处迁移
- [ ] T8: ArticleServiceImpl → L190 increment / L194 expire / L203 get / L212 set 4 处迁移
- [ ] T9: CommentServiceImpl → L329 hasKey / L334 set / L337 increment / L339 decrement 4 处迁移
- [ ] T10: ViewCountFlushJob → 注入 RedisOperator；L70 getAndDelete / L95 execute 改 scanKeys(pattern, limit)；scan 失败返回 empty list 不抛错
- [ ] T11: CommentCountFlushJob → L72 getAndDelete / L97 execute 同样迁移 scanKeys
- [ ] T12: UserServiceImpl → 注入 RedisOperator；L260 / L261 delete；L330 / L331 delete 迁移
- [ ] T13: `mvn -pl spring-cloud-common-core,spring-cloud-common-satoken,spring-cloud-blog,spring-cloud-system,spring-cloud-auth -am compile -DskipTests` 通过
- [ ] T14: `mvn -pl spring-cloud-common-core,spring-cloud-common-satoken,spring-cloud-blog,spring-cloud-system,spring-cloud-auth -am checkstyle:check`（0 violations）
- [ ] T15: 影响模块 test：`mvn -pl spring-cloud-common-satoken,spring-cloud-auth,spring-cloud-blog -am test`（Satoken StpInterfaceImplTest / Auth 11 条 + Blog 现有测试全通过）
- [ ] T16: Git 主代码提交规范首行 `feat(backend): [C-P1-04] RedisOperator 异常降级封装 + 6 模块 13+ 调用点迁移`
- [ ] T17: Checklist C-P1-04 回写 ✅ + 实际工时 + commit hash
- [ ] T18: Git docs 回写提交（规范格式）

## 跨 AI 断点恢复 10 步（5 分钟工作流）
1. `git log -1` → HEAD 是否 WIP；
2. `openspec status --changes fix-p1-backend-redis-operator` → 状态；
3. 打开 checklist C-P1-04 行；
4. 读本 tasks.md 未勾选项从第一个 Tn 继续；
5. 确认 common-core 是否已经存在 RedisOperator；
6. 如 T5 未开始，直接从 T5 开始；
7. 每次迁移完一个模块，compile 一次，避免积累错误；
8. 更新 `openspec/changes/fix-p1-backend-redis-operator/tasks.md` 的 `- [ ]` 为 `- [x]`；
9. 最后回写 C-P1-04 真实 commit hash 与实际工时；
10. Git 双提交。
