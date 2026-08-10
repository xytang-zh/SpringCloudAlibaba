## MODIFIED Requirements

<!-- 本 delta 通过 REMOVED 移除行为埋点写入需求；登录/登出事件的埋点实现随代码一并删除 -->

## REMOVED Requirements

### Requirement: 行为埋点写入 MongoDB

**Reason**: 学习项目不关注行为埋点，无行为分析消费方；登录/登出埋点实现（`AuthServiceImpl.traceBehavior`）随本变更删除，避免未使用的技术债。数据库 `behavior_trace` 集合由 `infra-docker-managed` 任务统一处理，不在本变更范围。

**Migration**: 删除 `spring-cloud-common-mongo` 的 `BehaviorTraceDoc` 与 `MongoLogWriter.saveBehaviorTrace()`，删除 `spring-cloud-auth` 的埋点调用；`behavior_trace` 集合及初始化脚本保留，由 `infra-docker-managed` 任务从数据库侧移除。