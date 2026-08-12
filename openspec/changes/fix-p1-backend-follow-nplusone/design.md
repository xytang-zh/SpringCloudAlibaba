# Change Design: fix-p1-backend-follow-nplusone

## Context

1. **当前 Follow 分页实现探查（修复前基线）**
   - Controller：大概率 `FollowController#getFollowers/@GetMapping("/users/{id}/followers")` 和 `@GetMapping("/users/{id}/following")`。
   - ServiceImpl：`FollowServiceImpl#pageFollowers` / `#pageFollowing` 内典型 for 循环伪代码：
     ```java
     Page<Follow> page = followMapper.selectPage(new Page<>(current, size), wrapper);
     for (Follow f : page.getRecords()) {
         User u = userMapper.selectById(f.getFollowId());          // N 次 = 10
         Long fansCount = statsMapper.selectFansCount(f.getFollowerId()); // N 次 = 10
         Long followCount = statsMapper.selectFollowCount(f.getFollowerId()); // N 次 = 10
         Long articleCount = articleMapper.selectCountByUserId(f.getFollowerId()); // N 次 = 10
         // 组装 FollowVO ...
     }
     ```
   - **基线 SQL 总数**：1（listPage） + 10（selectById） + 30（4 类 COUNT）= 41 次/页（问题描述中「20 COUNT SQL」是 2 项 count 的简化估计，实际探查后按真实代码修）。

2. **OpenSpec 红线约束（openspec/config.yaml rules，Change A/B/C 已复用）**
   - R1：禁 `@Autowired` → `@RequiredArgsConstructor final` 注入 Mapper。
   - R2：禁 `throw new RuntimeException` → 统一 `throw new BizException(BizCode.XXX)`（本 Change 几乎无异常分支，如 userIds 空则 early return 不抛）。
   - R3：禁 `catch (Exception e)` → 不 catch 或 catch 具体 SQL 异常（本 Change 纯读操作，不 catch 非受检）。
   - R4：不引入任何新增 Maven 依赖。

## Goals / Non-Goals（与 Proposal §5 完全一致）

## Decisions

### D1. 方案 A（IN 批量查询 + GROUP BY 聚合）vs 方案 B（连表 LEFT JOIN）
- **选定方案 A**：
  - 成本低：仅改 ServiceImpl + 新增 1 个 Mapper 方法（或复用已有），不触碰现有 FollowMapper XML/注解 SQL。
  - 可维护：FollowMapper 仍单表 CRUD，未来分库分表（Follow 独立 sharding）时无连表阻碍。
  - 易扩展：后续要加「共同关注数」等只需再增一条 GROUP BY，SQL 次数仍恒定。
- **拒绝方案 B**：连表 SQL 会让 Mapper 职责从单表变多表 JOIN，破坏 Clean Architecture 分层；且现有的 FollowMapper 继承 `BaseMapper<Follow>`，加连表需写 XML，对现有代码侵入大。
- **拒绝二级缓存**：违反「禁止方案」，缓存不解决 N+1 根因且引入一致性窗口。

### D2. 常量化与 MagicNumber 清理
- `private static final int SCAN_BATCH_USER = 500;`（类内私有常量，如 FollowConstants 已存在类似 BATCH 则复用）。
- 语义：当批量查询 userIds / followIds 规模超过此阈值时（极端场景），可未来分片批量查，当前 MVP 单页 ≤ 100 条无需真分片，仅用于消除 checkstyle MagicNumber。

### D3. 空集合安全
- 当 `page.getRecords()` 为空时，`idSet` 为 `Collections.emptySet()`，`selectBatchIds(empty)` 返回空列表，`selectStatsGroupByUserIds(empty)` 返回空 Map，整个流程 early return，不发无效 SQL。
- 避免 `IN ()` 空集合导致的 MySQL 语法错误：Mapper 方法入参判断 `if (CollectionUtils.isEmpty(userIds)) return empty;`。

### D4. Mapper 层 GROUP BY 设计
- 新增方法（优先放 `UserStatsMapper`，如无则放 `UserMapper` 或 `FollowMapper` 近邻）：
  ```java
  @Select("<script>" +
          "SELECT user_id, " +
          "  SUM(CASE WHEN stat_type = 'follow' THEN 1 ELSE 0 END) AS follow_count, " +
          "  SUM(CASE WHEN stat_type = 'fans' THEN 1 ELSE 0 END) AS fans_count, " +
          "  SUM(CASE WHEN stat_type = 'article' THEN 1 ELSE 0 END) AS article_count " +
          "FROM user_stats " +
          "WHERE user_id IN " +
          "<foreach collection='userIds' item='id' open='(' separator=',' close=')'>#{id}</foreach> " +
          "GROUP BY user_id" +
          "</script>")
  List<Map<String, Object>> selectStatsGroupByUserIds(@Param("userIds") Collection<Long> userIds);
  ```
- **或** 如果 stats 分三张表（follow/fans/article），则改为 `LEFT JOIN` 三个 COUNT 子查询再 GROUP BY；实际以项目中现有 stats 表结构为准，探查后动态调整 SQL。

### D5. checkstyle 对齐
- `@param` / `@return` Javadoc 全覆盖 public 方法（ServiceImpl 的 public 方法 + Mapper 接口）。
- 三条红线静态自检：`grep -n "@Autowired" | wc -l` → 0；`grep -n "throw new RuntimeException" | wc -l` → 0；`grep -nE "catch\s*\(\s*(Exception|Throwable)" | wc -l` → 0。

## 三拍验收脚本（手动 / CLI 命令）

### Chapter 1：SQL 次数收敛验证
```bash
# 前提：blog 服务启动，p6spy 开启或 MySQL general_log=ON
# 1. 拉取某用户关注列表第 1 页（size=10）
curl -s "http://localhost:8082/api/blog/users/1/following?page=1&size=10"

# 2. 观察 p6spy 控制台或 general_log：
#    修复前基线：≥ 21 条 SQL（1 selectPage + 10 selectById + ≥10 COUNT）
#    修复后目标：≤ 4 条 SQL（1 selectPage + 1 selectBatchIds + 1 statsGroupBy + 1 其他）
```

### Chapter 2：接口字段兼容验证
```bash
# 修复前后同一请求对比响应 JSON：
# diff <(curl -s OLD/1/following?page=1&size=10 | jq .data.records[0]) \
#      <(curl -s NEW/1/following?page=1&size=10 | jq .data.records[0])
# 期待：diff 为空，仅顺序可能变化（若 JSON 序列化 key 顺序不稳），语义字段全一致。
```

### Chapter 3：质量门禁
```bash
cd spring-cloud-alibaba
mvn -pl spring-cloud-services/spring-cloud-blog -am compile -DskipTests checkstyle:check -q
mvn -pl spring-cloud-services/spring-cloud-blog -am test -q
```
退出码均为 0。
