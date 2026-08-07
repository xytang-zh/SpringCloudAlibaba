## Why

XXL-JOB Admin（3.4.2，端口 8099）已随基础设施 7 件套就绪（`xxl_job` 库 8 张表已初始化），但**无任何服务集成 xxl-job-core**：无执行器、无任务，"建了没用"。同时三个真实调度诉求无载体——文章阅读量仍 SQL 直增（高并发写压力大）、`operation_log` 集合只写不归档（持续膨胀）、TASK-01 的 `es_sync_task` 本地消息表缺补偿执行者。本次把服务端接入 XXL-JOB，落地 ES 增量补偿、阅读量回写、操作日志归档三个任务。

## What Changes

- **新增 `spring-cloud-common-xxljob` 公共子模块**（基建）：下沉 `XxlJobConfig` 自动装配（`XxlJobSpringExecutor`，`xxl.job.*` 配置经 `@Value` 注入，禁止硬编码）+ 通用 Job 工具；父 POM `<modules>`/dependencyManagement 与 `spring-cloud-common/pom.xml` 登记。
- **三服务接入执行器**：`spring-cloud-system`（端口 10000）/`spring-cloud-article`（10011）/`spring-cloud-comment`（10012）pom 增加 `xxl-job-core`（版本由父 POM 统一声明 3.4.2），`XxlJobConfig` 经 common-xxljob 自动装配，appname 分别 `sca-system`/`sca-article`/`sca-comment`。
- **任务 A：ES 增量补偿同步**（`spring-cloud-article`）：`EsSyncCompensateJob` 消费 TASK-01 的 `es_sync_task` 表，扫描 `sync_status IN (0,2) AND retry_count < 5` 重试，成功置 1、失败计数+1 记 `last_error`；SQL 先做表存在性检查（`EXISTS`），表不存在时任务跳过不报错（容忍 TASK-01 未落地）。
- **任务 B：文章阅读量回写**（`spring-cloud-article`）：阅读量计数由 SQL 直增 `views+1` 改为 Redis `article:views:{id}` INCR 缓冲；详情读接口返回 Redis 值 + MySQL 落库值合并口径；`ViewCountFlushJob` 定时用 `SCAN` 扫描增量批量 `UPDATE t_article SET views = views + delta`，用 `@DistributedLock` 防并发回写。
- **任务 C：操作日志归档**（`spring-cloud-system`）：MySQL `sca_system` 建按月冷表 `biz_operation_log_YYYYMM`（Flyway 建基础结构 + 任务内动态建当月表），字段对齐 `OperationLogDoc`；`OperationLogArchiveJob` 分页拉取 `operation_log` 中 `createTime < 上月` 文档，批量插冷表后删除 Mongo 文档（先插后删，防丢数据）；提供冷表分页查询接口证明有消费方。
- **Nacos 配置同步**：`script/sql/mysql/03-nacos-config.sql` 三服务 yaml 增加 `xxl.job.*`（admin 地址/accessToken/executor appname+port+logpath），快照重放。

## Capabilities

### New Capabilities

- `xxl-job-integration`: 服务端 XXL-JOB 接入契约——common-xxljob 公共子模块能力、三服务执行器注册（appname/端口/accessToken）、三个 `@XxlJob` 任务（ES 补偿/阅读量回写/日志归档）的触发与重试语义、`es_sync_task` 表消费契约（与 TASK-01 共用）、阅读量 Redis 缓冲口径。

### Modified Capabilities

- `mongo-persistence`: 操作日志归档动作——`operation_log` 集合自"只写"新增"按月归档至 MySQL 冷表并删除旧文档"的消费行为（先插后删、按 `_id` 幂等）。

## Impact

- **模块**：
  - `spring-cloud-alibaba/pom.xml`（properties + dependencyManagement 增加 `xxl-job-core` 3.4.2、`spring-cloud-common-xxljob`）
  - `spring-cloud-common/pom.xml`（modules 登记 xxljob 子模块）
  - `spring-cloud-common/spring-cloud-common-xxljob/`（新建：XxlJobConfig + AutoConfiguration.imports + 通用 Job 工具）
  - `spring-cloud-services/spring-cloud-system/{pom,src}`（+ xxl-job-core；OperationLogArchiveJob、冷表查询、Flyway 迁移）
  - `spring-cloud-services/spring-cloud-article/{pom,src}`（+ xxl-job-core；EsSyncCompensateJob、ViewCountFlushJob、阅读量 Redis 改造）
  - `spring-cloud-services/spring-cloud-comment/pom.xml`（+ xxl-job-core）
  - `script/sql/mysql/03-nacos-config.sql`（三服务加 `xxl.job.*`）
  - `script/sql/mysql/`（如新增冷表基础结构迁移脚本）
- **依赖**：`com.xuxueli:xxl-job-core:3.4.2`（父 POM 统一声明，子模块不写版本号）
- **前置依赖**：TASK-01（`es_sync_task` 表）——本 change 任务 A 以表存在性检查容忍其未落地，表就绪后自动生效；TASK-01 的 Flyway 迁移负责建表，本 change 只读不建。

## Non-goals

- **TASK-01（ES 全文检索）**：索引设计、写库后双写、全量灌入、搜索 API、前端 Search.vue，均不在本 change 内；本 change 只实现 `es_sync_task` 的补偿消费侧。
- **ES 索引同步逻辑**：任务 A 重试时"如何重新同步到 ES"的具体写入逻辑依赖 TASK-01 的索引定义，本 change 只调度扫描与状态流转，同步动作调 TASK-01 提供的服务方法（若 TASK-01 未落地则记失败/跳过）。
- **前端改动**：本次无前端代码变更。
- **xxl-job-core 版本兼容性**：版本 3.4.2 与 Spring Boot 3.5 的兼容性在实施步骤 0 用 context7 核实，若存在兼容问题则在任务内调整版本（同步 compose 镜像版本），不改变本 change 的契约范围。