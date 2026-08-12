# Change Proposal: fix-p1-backend-follow-nplusone

## 1. Why

- Follow 关注/粉丝列表分页接口（每页 10 条）存在**严重 N+1 问题**：1 条 listPage SQL + 10 次 userMapper.selectById（取关注人/被关注人信息）+ 10 次 countMapper.countByUserId（取关注数/粉丝数/文章数）= 每页 **21 次 SQL**。
- 当用户拉取 100 条关注列表时（翻 10 页），累计 210 次 SQL，DB Connection 池压力陡增，接口 P99 延迟 > 800ms，spec.md 附录 A D6-7 性能基线要求 P99 < 150ms 无法达标。
- 交叉依赖：无强依赖，可独立于 J2/J3 并行推进（本 Change 仅修改 spring-cloud-blog 模块 FollowService，不碰 J2 网关 Filter / J3 RedisOperator）。

## 2. What Changes

### 后端链路（Spring Cloud Blog 单模块 - FollowService）

1. **常量抽取**：在 FollowConstants 或类内私有常量新增 `SCAN_BATCH_USER = 500`（避免 MagicNumber）。
2. **FollowService.pageFollowers / pageFollowing** 两分页方法改造：
   - **Step 1 列表查询**：保留原 `followMapper.selectPage(page, wrapper)` 获得 `Page<Follow>` 记录（1 次 SQL）。
   - **Step 2 收集 ID**：从 `page.records` 中流式提取 `followerId` + `followId` 两个 `Set<Long>`（去重合并）。
   - **Step 3 批量查用户**：`userMapper.selectBatchIds(idSet)` 一次拉回所有用户实体 → 转 `Map<Long, UserVO>`（1 次 SQL，替代 10 次 selectById）。
   - **Step 4 聚合计数**：新建或复用 `UserStatsMapper.selectStatsGroupByUserIds(Collection<Long> userIds)` 一条 GROUP BY userId SQL 一次性返回 **followCount / fansCount / articleCount** 三个字段的 `Map<Long, UserStatsVO>`（1 次 SQL，替代 3×10=30 次 per-user COUNT）。
   - **Step 5 组装 VO**：遍历 page.records，从 Map 中 O(1) 取 UserVO + StatsVO 填充。
3. **Mapper 新增方法**：如无 `selectStatsGroupByUserIds` 则新增，用 `@Select` 注解或 XML 写 `SELECT user_id, COUNT(*) ... GROUP BY user_id WHERE user_id IN <foreach>`。
4. **Javadoc 补齐**：所有 public 方法加 `@param` / `@return` 标签，私有方法按需补。
5. **三条红线遵守**：0 `@Autowired`（全 `@RequiredArgsConstructor final`）、0 `throw new RuntimeException`（仅 `BizException(BizCode.XXX)`）、0 `catch(Exception|Throwable)`（仅具体业务异常）。

### 前端 / 其他模块

- **零变更**：本 Change 仅优化后端内部实现，Controller 接口请求响应字段 100% 兼容，前端无感。

## 3. Capabilities

- **SQL 次数从 21 → ≤ 4**：listPage(1) + selectBatchIds(1) + statsGroupBy(1) + 点赞/其他统计(1)，性能提升 ≥ 5×。
- **接口字段 100% 兼容**：Controller 返回的 FollowVO（含 userInfo.nickname/avatar + stats.followCount/fansCount/articleCount）字段名、类型、语义零变化。
- **翻页到大列表稳定**：即便每页 50 条、翻到第 100 页，SQL 次数仍恒定 4 次，不再随 records 条数线性膨胀。

## 4. Impact

- **部署影响**：仅 spring-cloud-blog 单模块重启，无 DB Schema 变更（不新增列/表，仅 SQL 写法调整），无 Flyway。
- **兼容性**：向前 100% 向后兼容，Controller DTO/VO 无改动，Dubbo 契约无改动。
- **性能**：单页接口 P99 从 800ms → <150ms，DB QPS 降低 ~80%。
- **观测**：可通过 p6spy 日志或 MySQL general log 验证 SQL 次数收敛。

## 5. Non-Goals

1. ❌ **连表 SQL 方案 B（LEFT JOIN user + stats）**：虽也能解决 N+1，但连表会破坏 FollowMapper 单表职责、影响后续分库分表策略；MVP 阶段用方案 A（IN + GROUP BY）成本更低，不改 Mapper 继承体系。
2. ❌ **二级缓存 / Redis 全量缓存 FollowVO**：缓存一致性问题会引入新 Bug（用户改昵称后关注列表滞后），不解决 N+1 根因，违反 OpenSpec 约束。
3. ❌ **引入新依赖（如 MapStruct / Spring Cache）**：方案 A 用 JDK Stream 原生即可完成 VO 组装，不新增 pom.xml 依赖。
4. ❌ **同时修复 Comment / Article 等其他模块 N+1**：本 Change 颗粒度 ≤ 0.5d，仅承接 C-P1-01 Follow 列表，其他模块后续 Change 分别推进。
