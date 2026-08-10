## Why

本项目是学习项目，行为埋点（登录/登出等事件写入 MongoDB `behavior_trace` 集合）不属于学习重点，且暂无行为分析消费方。当前行为埋点贯穿后端代码、公共模块、文档与规范，属于未充分使用的技术债，应移除实现逻辑以简化项目。**数据库侧（`behavior_trace` 集合、初始化脚本）由进行中的 `infra-docker-managed` 任务统一处理，本变更不做数据库改动。**

## What Changes

- **BREAKING** 删除后端行为埋点代码：
  - 删除 `spring-cloud-common-mongo` 的 `document/BehaviorTraceDoc.java` 文档类
  - 删除 `MongoLogWriter.saveBehaviorTrace()` 方法（保留操作日志/文章草稿箱方法）
  - 删除 `spring-cloud-auth` 的 `AuthServiceImpl.traceBehavior()` 方法及登录/注销 2 处埋点调用，清理相关 import
- **修改文档**：根 `CLAUDE.md`、`spring-cloud-alibaba/CLAUDE.md`、`spring-cloud-common/CLAUDE.md`、`script/CLAUDE.md`、`script/docker/docker-compose.yml` 中"行为埋点"相关描述移除（操作日志/文章草稿箱描述保留）
- **修改 specs**：`mongo-persistence` 移除"行为埋点写入 MongoDB"需求、`mongodb-collections` 移除"行为埋点集合结构"需求，两个 spec 的 Purpose 由"三路/三集合"改为"两路/两集合"
- **Non-goal**：数据库 `behavior_trace` 集合、`script/sql/mongodb/01-init-collections.js`、`infra-docker-managed` 任务中的行为埋点内容**保留不动**（由该任务处理）

## Capabilities

### New Capabilities

<!-- 无新增能力域 -->

### Modified Capabilities

- `mongo-persistence`: 移除"行为埋点写入 MongoDB"需求；Purpose 由"操作日志、行为埋点、文章草稿箱三路"改为"操作日志、文章草稿箱两路"
- `mongodb-collections`: 移除"行为埋点集合结构"需求及集合初始化中的 behavior_trace；Purpose 由"三个集合"改为"两个集合"

## Impact

- **后端代码**：`spring-cloud-common-mongo`（删 BehaviorTraceDoc、MongoLogWriter.saveBehaviorTrace）、`spring-cloud-auth`（删 AuthServiceImpl 埋点逻辑与 import）
- **文档**：仓库根、`spring-cloud-alibaba`、`spring-cloud-common`、`script` 的 CLAUDE.md 及 `docker-compose.yml`
- **规范**：`openspec/specs/mongo-persistence/spec.md`、`openspec/specs/mongodb-collections/spec.md`
- **不受影响**：MongoDB `behavior_trace` 集合与初始化脚本（数据库由 `infra-docker-managed` 任务处理）、操作日志、文章草稿箱、前端（无行为埋点）