# Tasks — remove-behavior-trace

> 删除行为埋点（非数据库部分）实现逻辑。数据库 `behavior_trace` 集合与 `infra-docker-managed` 任务保留不动。

## 1. 删除后端实现逻辑

- [x] 1.1 删除 `spring-cloud-common-mongo/src/main/java/com/xytang/common/mongo/document/BehaviorTraceDoc.java` 文档类
- [x] 1.2 `MongoLogWriter.java` 删除 `saveBehaviorTrace()` 方法及 `BehaviorTraceDoc` import（保留 `saveOperationLog`/`saveArticleDraft` 等）
- [x] 1.3 `AuthServiceImpl.java` 删除 `traceBehavior()` 私有方法与登录/注销 2 处调用点，清理 `BehaviorTraceDoc`/`MongoLogWriter` import；若 `mongoLogWriterProvider` 仅埋点使用则一并移除字段与 `ObjectProvider` import
- [x] 1.4 验收：`mvn clean install -DskipTests` 全量编译通过（含 checkstyle）；`grep -r "BehaviorTrace\|saveBehaviorTrace\|traceBehavior" spring-cloud-alibaba` 无残留

## 2. 更新文档

- [x] 2.1 根 `CLAUDE.md`：移除第 82、193 行"行为埋点"字样（保留操作日志/文章草稿箱）
- [x] 2.2 `spring-cloud-alibaba/CLAUDE.md`：移除技术栈映射表中"行为埋点"描述
- [x] 2.3 `spring-cloud-common/CLAUDE.md`：common-mongo 子模块描述由"三集合文档（OperationLogDoc/BehaviorTraceDoc/ArticleDraftDoc）"改为"两集合文档（OperationLogDoc/ArticleDraftDoc）"
- [x] 2.4 `script/CLAUDE.md`：移除第 34、50 行"behavior_trace/行为埋点"
- [x] 2.5 `script/docker/docker-compose.yml`：移除第 8、162 行注释中"行为埋点"
- [x] 2.6 验收：`grep -r "行为埋点\|behavior_trace" CLAUDE.md spring-cloud-alibaba/CLAUDE.md spring-cloud-common spring-cloud-services script/` 无残留（`script/sql/mongodb/01-init-collections.js` 与 `openspec/changes/infra-docker-managed/` 除外——数据库侧由该任务处理）

## 3. 编译与全量验证

- [x] 3.1 后端全量：`mvn clean install -DskipTests` 编译通过（含 checkstyle）
- [x] 3.2 前端回归：`pnpm typecheck` 通过（确认无行为埋点前端依赖）
- [x] 3.3 运行时冒烟：启动 blog/auth/system/gateway 后，登录/登出接口正常（不再写行为埋点，无 Mongo 依赖报错），操作日志/文章草稿箱功能不受影响