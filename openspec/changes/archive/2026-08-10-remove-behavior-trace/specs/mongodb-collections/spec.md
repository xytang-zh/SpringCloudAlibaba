## MODIFIED Requirements

<!-- 本 delta 通过 REMOVED 移除行为埋点集合结构需求；数据库集合本身由 infra-docker-managed 任务处理，本变更仅移除规范层面的行为埋点契约 -->

## REMOVED Requirements

### Requirement: 行为埋点集合结构

**Reason**: 学习项目不关注行为埋点，该集合结构与"行为埋点写入 MongoDB"需求一并移除；`common_behavior_trace` 集合的初始化与删除由 `infra-docker-managed` 任务从数据库侧统一处理，不在本变更范围。

**Migration**: 从 `mongodb-collections` 规范中移除 `behavior_trace` 集合结构定义与初始化契约；`script/sql/mongodb/01-init-collections.js` 及 `infra-docker-managed` 变更保留，由其负责数据库集合的最终处理。