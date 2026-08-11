# Change H Tasks: fix-p1-backend-d67-baseline

## 待办事项

- [x] T1: 创建 Change H 四件套骨架：.openspec.yaml + proposal.md + design.md + tasks.md
- [x] T2: Proposal.md 5 章（Why/What Changes/Capabilities/Impact/Non-Goals）完成
- [x] T3: Design.md Context 3 条 + D1~D4 决策 + 关键代码骨架 + 三章两拍验收脚本
- [ ] T4: 检查 spring-cloud-common-web pom 是否含 dubbo 依赖，若无则加 `<optional>true</optional>`
- [ ] T5: **C-P1-05** MenuController.myMenus 加 `@SaCheckLogin` 注解（1 行改动）
- [ ] T6: **C-P1-06** GlobalExceptionHandler 按设计顺序新增 5 类 catch（5 个方法，先小后大顺序）
- [ ] T7: **C-P1-06** GlobalExceptionHandler 删除 `catch(Exception.class)` 兜底方法（L150-L155）
- [ ] T8: `mvn -pl spring-cloud-common/spring-cloud-common-web,spring-cloud-services/spring-cloud-system,spring-cloud-gateway -am compile -DskipTests -q` 通过
- [ ] T9: `mvn -pl spring-cloud-common/spring-cloud-common-web,spring-cloud-services/spring-cloud-system,spring-cloud-gateway -am checkstyle:check -q` 通过
- [ ] T10: Git 主代码 commit 首行：`feat(backend): [C-P1-05+C-P1-06] Menu 鉴权 Sa-Token 对齐 + GlobalException 补 6 类关键异常`
- [ ] T11: 回写 issues-checklist.md：C-P1-05 行 ✅ + 实际工时 0.2d + commit hash；C-P1-06 行 ✅ + 实际工时 0.5d + commit hash
- [ ] T12: Git docs 回写 commit（规范格式）

## 跨 AI 断点恢复 10 步（5 分钟工作流）
1. `git log -1` → HEAD 是否为 WIP；
2. 读本 tasks.md 未勾选 Tn 从第一个继续；
3. MenuController 若未加 @SaCheckLogin → 先 T5（1 行）；
4. GlobalExceptionHandler 先检查 5 类 catch 是否已存在（T6），未存在按顺序补；
5. T7 检查是否还有 `catch(Exception.class)`，有则删；
6. T4 检查 pom.xml dubbo 依赖；
7. 每次改完一个文件，单独 `mvn -pl xxx compile` 跑一下避免累积错误；
8. 质量门禁 T8+T9；
9. 回写 checklist 两行（L80+L81）；
10. Git 双提交收尾。
