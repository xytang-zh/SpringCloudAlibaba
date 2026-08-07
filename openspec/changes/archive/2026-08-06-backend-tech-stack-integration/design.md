## Context

- 动机见 `proposal.md - Why`。基础设施 7 件套（`script/docker/docker-compose.yml`）已 healthy 运行，PG 建好空的 `sca_comment` 库，MongoDB 建好 `sca_log` 三集合（`operation_log`/`behavior_trace`/`article_draft`），建表契约见 `openspec/specs/comment-postgres` 与 `openspec/specs/mongodb-collections`。
- 服务端现状：comment 数据源为 MySQL `sca_system`（配置在 Nacos `spring-cloud-comment.yaml`，快照存 `script/sql/mysql/03-nacos-config.sql`，dynamic-datasource 单主源 `master`）；操作日志 `OperationLogAspect` 仅 `log.info` 输出不落库；article 草稿为 `t_article.status=1` 状态字段；无任何 MongoDB/ES 依赖。
- 前置：TASK-01（单独先行）已给 comment 加 `flyway-core + flyway-database-postgresql` 依赖并改写 PG 方言 `V1.0.0__init_comment_tables.sql`，本 change 在其上完成数据源切换与 `flyway.enabled=true`。
- 父 POM 已导入 `spring-boot-dependencies` BOM：`org.postgresql:postgresql`、`spring-boot-starter-data-mongodb` 版本均由 BOM 管理，子模块不写版本号。

## Goals / Non-Goals

**Goals:**
- comment 数据源切 PG `sca_comment` 并启用 Flyway 建表，评论 CRUD 全链路走 PG。
- 新增 `spring-cloud-common-mongo` 公共子模块，承载 MongoDB 连接配置、三集合文档 POJO 与写入封装，自动装配开箱即用。
- 操作日志异步落 `operation_log`；auth 服务登录/登出埋点落 `behavior_trace`；article 草稿完整迁移 `article_draft`。
- Nacos 配置与 `03-nacos-config.sql` 快照同步更新。

**Non-Goals:**
- 不做 ES 全文检索与 XXL-JOB 调度（TASK-02 模块 C/D，留待后续 change）。
- 不做网关请求级行为埋点（本次仅 auth 登录/登出关键事件）。
- 不做存量草稿/评论数据迁移（学习项目无真实存量数据，直接切换）。
- 本次原则上是"新能力接入"，不引入前端改动。

## Decisions

### 决策 1：comment 数据源切换方式 —— 直接改 dynamic-datasource 单主源为 PG

comment 服务仅依赖一个业务库，无需多数据源。直接在 Nacos `spring-cloud-comment.yaml` 的 `spring.datasource.dynamic.datasource.master` 上把 `driver-class-name`/`url`/`username`/`password` 改为 PG，`primary: master` 不变。

- **替代方案**：引入 PG+MySQL 双数据源（`master`+`slave`）——comment 无跨库需求，徒增复杂度，不选。
- **理由**：改动最小，MyBatis-Plus 分页插件对 PG 的 `LIMIT/OFFSET` 原生适配，无需改 `common-mybatis`。

### 决策 2：Flyway 启用时机

TASK-01 只加依赖与方言脚本，`enabled` 保持 false。本 change 在 Nacos 配置加 `spring.flyway.enabled: true`（TASK-01 已规划 `baseline-on-migrate: true`）。PG 库是新库，无历史 schema，首次启动即建表。

### 决策 3：新增 `spring-cloud-common-mongo` 子模块

新建子模块，依赖 `spring-boot-starter-data-mongodb`（BOM 管版本）+ `spring-cloud-common-core`，提供：

```
com.xytang.common.mongo
├── config/MongoAutoConfiguration       MongoTemplate 自动装配（@ConditionalOnClass/@ConditionalOnMissingBean）
├── document/OperationLogDoc             → sca_log.operation_log（字段对齐 mongodb-collections）
├── document/BehaviorTraceDoc            → sca_log.behavior_trace
├── document/ArticleDraftDoc             → sca_log.article_draft
└── writer/MongoLogWriter                通用写入封装（插入 + 索引保障）
```

并在 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 声明入口。父 POM `dependencyManagement` 与 `spring-cloud-common/pom.xml` `<modules>` 同步登记。

- **替代方案**：把 MongoDB 能力直接塞进 `common-web` —— 草稿箱（article）与埋点（auth）复用不便，且违反"能力下沉分层"，不选。
- **理由**：符合 6 大公共子模块"单一职责、开箱即用"的既有模式。

### 决策 4：操作日志异步写 MongoDB

`OperationLogAspect` 保留本地 `log.info`（快速诊断），并新增异步写入 `operation_log`：注入 `ObjectProvider<MongoLogWriter>`，存在则提交到显式配置的线程池（`@Async` + 显式 `ThreadPoolTaskExecutor`，禁止 `Executors.newXxx`），不存在则仅本地日志（兼容不依赖 mongo 的服务）。敏感入参（密码/Token 等）在现 `sanitizeArgs` 基础上做关键字脱敏。

- **替代方案**：同步写 Mongo —— 阻塞业务请求、放大日志链路耗时，不选。
- **理由**：异步不阻塞业务，符合 spec「操作日志不阻塞业务」验收。

### 决策 5：行为埋点范围 —— auth 登录/登出

在 auth 服务登录成功、登出事件处写入 `behavior_trace`（`eventType=login/logout`，含 `userId`/`ip`/`createTime`）。网关请求级埋点（webflux、无统一用户态）本次不做，留待后续 change。

- **替代方案**：网关对所有请求埋点 —— 需处理 webflux 线程模型与用户态透传，复杂度高，且 spec 未强制到请求级，不选。

### 决策 6：草稿箱完整迁移 MongoDB

article 草稿逻辑迁 `article_draft` 集合，存量 `t_article.status=1` 草稿模式废除：

```
保存草稿(ArticleCreateDTO.status=1) ──► article_draft 集合（作者隔离）
我的草稿 GET /my/drafts              ──► 查 article_draft（authorId + updateTime 倒序）
编辑草稿 GET /my/{id}                ──► 先从 article_draft 读，回退 t_article
发布草稿                             ──► 读 article_draft → 写 t_article(status=3) → 删除对应对应草稿文档
```

文章发布/更新接口保留 `status=1` 入参语义，但服务端将其路由到 MongoDB 草稿存储；`t_article` 仅承载正式文章（status=2/3/4）。

- **替代方案**：草稿双写/双读迁移期 —— 学习项目无存量草稿，直接切换，不做双读过渡。
- **理由**：符合 spec「草稿保存到 MongoDB」「草稿发布回写 MySQL」验收，且避免 MySQL 表内草稿/正式混杂。

### 决策 7：Nacos 配置与 SQL 快照同步

改动 `spring-cloud-comment.yaml`（数据源→PG、`flyway.enabled=true`）、`spring-cloud-article.yaml` 与 `spring-cloud-auth.yaml`（`spring.data.mongodb.uri=${MONGO_URI:mongodb://127.0.0.1:27017/sca_log}`）。所有配置变更后**必须**同步更新 `script/sql/mysql/03-nacos-config.sql` 快照（保持配置单一数据源，见 `spring-cloud-alibaba/CLAUDE.md` §11.4）。

## Risks / Trade-offs

- **comment 方言遗漏**（`IFNULL`/`DATE_FORMAT` 等 MySQL 私有函数残留）→ 按 `spring-cloud-services/CLAUDE.md` §7.3 逐处检查 XML/实体，改标准 SQL（`COALESCE`/`TO_CHAR`），启动后跑评论 CRUD 验证。
- **操作日志异步丢失**（线程池满/服务崩溃）→ 日志先本地输出兜底，Mongo 写入失败仅告警不抛业务异常。
- **草稿迁移破坏在读接口**（我的草稿/编辑）→ 保存、列表、发布、编辑四条路径同步改造，接口契约不变（前端无感）。
- **common-web 依赖 common-mongo**（与"common 子模块依赖须经 core 解耦"的规则有张力）→ 属 infra 能力层功能性依赖（操作日志需 Mongo 写入），不涉业务耦合；design 记录该取舍，后续可重构为事件驱动。
- **Mongo/ES 连接不可用导致服务启动失败** → 连接配置用环境变量默认值，`spring.data.mongodb` 自动配置失败时服务能降级启动（本地日志兜底）。

## Migration Plan

1. **分支**：`feature/tech-stack-backend`（Trunk-Based）。
2. **前置校验**：确认 TASK-01 已就位（comment pom 有 flyway 依赖、`V1.0.0` 为 PG 方言、`script/sql` 业务脚本已清理）。
3. **实施顺序**：common-mongo 子模块 → comment 切 PG（数据源+Flyway）→ 操作日志/埋点 → 草稿箱迁移 → Nacos 快照同步。
4. **验证**：`docker compose ps` 7 件 healthy；comment 启动 Flyway 建表、评论 CRUD 走 PG；`mongosh` 查三集合有数据且索引与 init 脚本一致；auth 登录触发埋点；草稿保存/列表/发布全链路。
5. **回滚**：恢复 `03-nacos-config.sql` 中 comment 数据源为 MySQL 并 `flyway.enabled=false`，移除 common-mongo 依赖与草稿 MongoDB 分支即可回到切前状态。