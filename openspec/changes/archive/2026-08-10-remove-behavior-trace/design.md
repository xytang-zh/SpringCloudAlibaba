## Context

行为埋点（登录/登出写入 MongoDB `behavior_trace`）当前实现于：`spring-cloud-common-mongo` 的 `BehaviorTraceDoc` 文档类与 `MongoLogWriter.saveBehaviorTrace()`，以及 `spring-cloud-auth` 的 `AuthServiceImpl.traceBehavior()`（登录/注销 2 处调用）。文档（CLAUDE.md、docker-compose 注释）与 specs（`mongo-persistence`、`mongodb-collections`）亦有行为埋点描述。数据库侧（`behavior_trace` 集合、`01-init-collections.js`）由进行中的 `infra-docker-managed` 任务统一处理，本变更不做数据库改动。

## Goals / Non-Goals

**Goals:**
- 删除后端行为埋点全部实现逻辑（文档类、写入方法、登录/注销调用点）
- 同步更新文档与 specs 中行为埋点描述（操作日志/文章草稿箱保留）
- 保持编译通过、checkstyle 合规

**Non-Goals:**
- 不删除数据库 `behavior_trace` 集合与初始化脚本（由 `infra-docker-managed` 任务处理）
- 不修改 `infra-docker-managed` 变更中的行为埋点内容
- 不动操作日志（`OperationLogDoc`）与文章草稿箱（`ArticleDraftDoc`）功能

## Decisions

### D1：删除范围按"非数据库实现逻辑"界定

删除 `BehaviorTraceDoc.java`、`MongoLogWriter.saveBehaviorTrace()`、`AuthServiceImpl.traceBehavior()` 及 2 处调用与相关 import。数据库集合与初始化脚本保留——`infra-docker-managed` 任务负责从数据库侧移除，避免两任务并发改数据库冲突。

### D2：MongoLogWriter 删除方法后保留其余

`MongoLogWriter` 为公共写入封装，删除 `saveBehaviorTrace()` 后仍保留操作日志与草稿箱方法（`saveOperationLog`/`saveArticleDraft` 等），不影响既有功能。`BehaviorTraceDoc` import 仅在 `AuthServiceImpl` 与 `MongoLogWriter` 出现，全删无残留。

### D3：AuthServiceImpl 清理

删除 `traceBehavior()` 私有方法与登录/注销 2 处调用后，检查 `mongoLogWriterProvider` 是否仍被使用（当前仅埋点用）；若仅埋点使用则一并移除该字段与 `ObjectProvider<MongoLogWriter>` import，避免无用依赖。

### D4：文档与 specs 同步

- 文档：根 CLAUDE.md、`spring-cloud-alibaba`、`spring-cloud-common`、`script` 的 CLAUDE.md 及 docker-compose 注释中移除"行为埋点"字样，保留操作日志/草稿箱
- specs：`mongo-persistence` 移除"行为埋点写入 MongoDB"需求、Purpose 改两路；`mongodb-collections` 移除"行为埋点集合结构"需求、Purpose 改两集合

## Risks / Trade-offs

- **[R1] infra-docker-managed 也在改 Mongo 相关代码**（如 `BehaviorTraceDoc` 的 `@Document` 已改为 `common_behavior_trace`）→ 本变更只删行为埋点逻辑，不触碰数据库集合定义；若 `infra-docker-managed` 与本次删除冲突（如仍引用 `BehaviorTraceDoc`），以实际编译结果为准协调
- **[R2] 删除后遗留未用方法/import** → 以 `mvn clean install` 编译 + checkstyle 把关，确保无残留引用
- **[R3] 文档遗漏** → tasks 中列出全部文档触点（8 处），逐项核对 grep 无"行为埋点"残留