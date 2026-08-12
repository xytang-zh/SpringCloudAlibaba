# Change Tasks: fix-p1-backend-follow-nplusone

> 预计 0.5d = 4h。Blocked：否（独立于 J2/J3）。前置：P0 全 13 项 ✅（checklist 已满足）。
> 关联：issues-checklist.md C-P1-01 行；不涉及 J2（C-P1-02 网关 Filter）/ J3（C-P1-04 RedisOperator）模块，互不修改对方文件。

## 10 步闭环任务清单

1. ✅ **s1** issues-checklist.md C-P1-01 标记 `⏳→🔄 处理中`，认领人 Trae，Change 名写入
2. ✅ **s2** 创建 Change 四件套：.openspec.yaml / proposal.md / design.md / tasks.md 骨架
3. ⏳ **s3** `openspec validate --changes fix-p1-backend-follow-nplusone` 通过
4. ⏳ **s4** 探查：grep 定位 FollowController + FollowServiceImpl 分页方法，记录 for 循环内实际 SQL 次数基线（N+M 总数）
5. ⏳ **s5** 修复代码：
   - s5a 常量 `SCAN_BATCH_USER = 500` 写入类内或 FollowConstants
   - s5b pageFollowers / pageFollowing 方法：records 提取 followerId+followId Set
   - s5c `userMapper.selectBatchIds(Set)` 转 `Map<Long, UserVO>`
   - s5d Mapper 新增/复用 `selectStatsGroupByUserIds(Collection<Long>)` GROUP BY 一条 SQL，转 `Map<Long, UserStatsVO>`
   - s5e for 循环改为从 Map 取数组装 VO，删除原 selectById / selectCount 逐条调用
6. ⏳ **s6** 代码规范：
   - s6a 全 public 方法补 Javadoc `@param` / `@return`
   - s6b 三条红线自检：grep @Autowired=0，grep RuntimeException=0，grep catch(Exception|Throwable)=0
   - s6c checkstyle 无 MagicNumber（SCAN_BATCH_USER 常量兜底）
7. ⏳ **s7** 验收：
   - s7a 临时日志（log.info 或 p6spy）打印修复前 SQL 次数基线
   - s7b 修复后跑同接口，验证 SQL ≤ 4 次，性能 ≥ 5×
8. ⏳ **s8** 质量门禁：
   - s8a `mvn -pl spring-cloud-services/spring-cloud-blog -am compile -DskipTests checkstyle:check -q` exit 0
   - s8b 如存在 FollowServiceTest 则跑 `mvn -pl spring-cloud-services/spring-cloud-blog -am test -q`，@Mock Mapper 验证逻辑
9. ⏳ **s9** Git 双提交：
   - s9a 主代码 commit：`feat(backend): [C-P1-01] Follow 分页 N+1 修复，IN 批量 + 聚合计数替代 20+ COUNT SQL`
   - s9b issues-checklist.md C-P1-01 回写：`✅ 已修复待验`、实际工时 ~0.5d、认领人 Trae、Commit hash（s9a 的真实 hash）、Change 名
   - s9c docs 回写 commit：`docs(checklist): [C-P1-01] Follow N+1 修复回写，commit=<hash>`
10. ⏳ **s10** 交付输出：返回 (s9a hash, s9c hash) + SQL 次数对比表 + 涉及文件清单 + 失败项列表（如全通过则 []）

## 10 步跨 AI 断点恢复工作流（接手 Agent 必读）

1. `cd {repoRoot} ; openspec status --change fix-p1-backend-follow-nplusone` → 看已勾选任务数
2. `git log -n 3 --oneline` → 存在 WIP 提交 → `git reset --soft HEAD~1` 恢复 staged
3. `grep -n "C-P1-01" openspec/specs/project-audit-issues/issues-checklist.md` → 看当前状态列
4. 对照上方 10 步清单，找到最后一个 ✅ 项的下一项作为断点起点
5. Read 最后变动文件：FollowServiceImpl.java / FollowController.java / UserStatsMapper.java 等
6. 决定接续动作：若是 s5 断点 → 先 `mvn compile` 验证当前代码是否能编过再补逻辑
7. 先跑门禁 `mvn checkstyle:check -pl spring-cloud-blog` 再写代码，避免先写再返工
8. s9 前必须先 `git status` 确认只改了 blog 模块 + checklist.md（禁止碰 J2 网关 / J3 RedisOperator）
9. Git 双提交严格按「先主代码 → 后 checklist 回写」顺序，不混在同一个 commit
10. 交付 s10 输出：commit hash pair、SQL 次数对比、涉及文件清单、失败项列表
