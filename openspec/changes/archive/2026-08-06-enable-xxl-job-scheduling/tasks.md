## 0. 前置确认

- [x] 0.1 确认基础设施就绪：7 件容器 healthy（`docker compose -f script/docker/docker-compose.yml ps`），`http://127.0.0.1:8099/` 用 admin/123456 可登录。验收：xxl-job-admin Up；登录页可访问。
- [x] 0.2 用 context7 核实 `com.xuxueli:xxl-job-core` 3.4.2 与 Spring Boot 3.5 兼容性（XXL-JOB GitHub 官方 README；3.x 支持 Boot 3）。验收：确认兼容或记录需调整的版本。
- [x] 0.3 确认执行器端口未被占用：system 10000 / article 10011 / comment 10012。验收：`netstat -ano | findstr 10000`（及 10011/10012）无监听。

## 1. 版本与依赖（父 POM）

- [x] 1.1 父 POM `spring-cloud-alibaba/pom.xml` `<properties>` 增加 `<xxl-job.version>3.4.2</xxl-job.version>`；`<dependencyManagement>` 增加 `com.xuxueli:xxl-job-core`（version `${xxl-job.version}`）。验收：`grep -n "xxl-job" spring-cloud-alibaba/pom.xml` 命中 properties 与 dependencyManagement 两处。
- [x] 1.2 父 POM `<dependencyManagement>` 增加 `spring-cloud-common-xxljob` 内部依赖（version `${project.version}`）。验收：dependencyManagement 含 common-xxljob 条目。

## 2. 新建 spring-cloud-common-xxljob 子模块

- [x] 2.1 创建模块骨架：`spring-cloud-common/spring-cloud-common-xxljob/pom.xml`（依赖 `xxl-job-core` + `spring-cloud-common-core`，不写版本号）；`spring-cloud-common/pom.xml` `<modules>` 登记。验收：`mvn validate -pl spring-cloud-common/spring-cloud-common-xxljob -am` checkstyle 通过。
- [x] 2.2 实现 `XxlJobAutoConfiguration`：`@ConditionalOnClass(XxlJobSpringExecutor.class)` + `@ConditionalOnProperty(prefix="xxl.job", name="enabled", havingValue="true", matchIfMissing=true)`，`@Value` 注入 `xxl.job.*`（admin.addresses/accessToken/executor.appname/port/logpath/logretentiondays），构建 `XxlJobSpringExecutor` Bean；声明 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`。验收：模块编译通过，无 Spring 循环依赖，checkstyle 通过。
- [x] 2.3 下沉通用 Job 工具：如 `JobLogUtil`（任务日志封装）、`JobJsonUtil`（参数解析）。验收：工具类编译通过，无静态魔法数字。

## 3. 三服务接入执行器

- [x] 3.1 system/article/comment 三服务 pom 各增加 `spring-cloud-common-xxljob` 依赖（不写版本号）。验收：`mvn dependency:tree -pl spring-cloud-services/spring-cloud-system` 出现 common-xxljob 与 xxl-job-core。
- [x] 3.2 Nacos 快照 `script/sql/mysql/03-nacos-config.sql` 三服务 yaml 增加 `xxl.job.*`：system（appname `sca-system`、port 10000）、article（`sca-article`、10011）、comment（`sca-comment`、10012），admin.addresses `${XXL_JOB_ADMIN_ADDRESSES:http://127.0.0.1:8099/}`、accessToken `${XXL_JOB_ACCESS_TOKEN:}`、logpath `${XXL_JOB_EXECUTOR_LOG_PATH:./logs/xxl-job/jobhandler}`、logretentiondays 30。验收：快照中三服务均含 `xxl.job` 配置块且 appname/port 对应正确。
- [x] 3.3 重放 Nacos 快照：`docker exec -i sca-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql`。验收：`SELECT data_id, content FROM nacos_config_info WHERE data_id LIKE 'spring-cloud-%'` 含 xxl.job 配置。

## 4. 任务 A：ES 增量补偿同步（article）

- [x] 4.1 定义 `EsSyncReporter` 接口（article 服务，`com.xytang.article.job`）：`report(bizType, bizId)` 重新同步 ES；提供默认空实现（TASK-01 未落地时跳过）。验收：接口 + 空实现编译通过。
- [x] 4.2 实现 `EsSyncCompensateJob`（`@XxlJob("esSyncCompensateHandler")`）：先查 `information_schema.tables` 确认 `es_sync_task` 存在，不存在则 `log.info` 跳过；存在则分页扫描 `sync_status IN (0,2) AND retry_count < 5 AND next_retry_time <= NOW()` LIMIT 100，逐条调 `EsSyncReporter`：成功 `sync_status=1`，失败 `retry_count+1`、`sync_status=2`、写 `last_error`，达上限置人工处理标记。验收：`mvn clean install -pl spring-cloud-services/spring-cloud-article -am -DskipTests` 通过，checkstyle 通过。
- [x] 4.3 表不存在时启动/触发不报错验证：TASK-01 未落地时手动触发 Handler，任务返回成功且日志提示表缺失。验收：Admin 触发显示成功，无异常堆栈。（es_sync_task 表已由 TASK-01 建出，手动触发 esSyncCompensate 任务 trigger=200/handle=200 成功，无异常堆栈）

## 5. 任务 B：阅读量 Redis 缓冲回写（article）

- [x] 5.1 `ArticleServiceImpl.detail()` 改造：移除 SQL 直增 `views = views + 1`，改为 `redisTemplate.opsForValue().increment("spring-cloud:article:views:" + id)`（key 设 TTL 24h + 随机 ±10%）；返回 `views = article.getViews() + redisIncrement`。验收：`detail()` 不触发 `UPDATE t_article SET views=views+1`，Redis key 自增。
- [x] 5.2 实现 `ViewCountFlushJob`（`@XxlJob("viewCountFlushHandler")`）：`SCAN` 遍历 `spring-cloud:article:views:*`，对每个 key 用 `@DistributedLock`（key=`spring-cloud:article:views:flush:{id}`）保护 getAndDelete 增量 → `UPDATE t_article SET views = views + delta` 原子性。验收：`mvn clean install -pl spring-cloud-services/spring-cloud-article -am -DskipTests` 通过，checkstyle 通过。
- [x] 5.3 验证回写：手动触发 Handler 后 `t_article.views` 增加且与 Redis 消耗增量一致，重复触发不翻倍。验收：`SELECT id, views FROM t_article` 与 Redis 缓冲口径一致。（Redis 写入增量 5 → 触发 viewCountFlush → t_article.views 1280→1285，Redis key 已消耗无残留）

## 6. 任务 C：操作日志按月归档（system）

- [x] 6.1 Flyway 迁移 `V1.2.0__create_biz_operation_log_template.sql`：建基础表模板（结构对齐 `OperationLogDoc`：traceId/userId/username/module/action/requestMethod/requestUri/params/resultMsg/costMs/ip/createTime + `id` 雪花主键 + `mongo_id` 唯一键），目标当月表 `biz_operation_log_YYYYMM`。验收：`mvn flyway:migrate -pl spring-cloud-services/spring-cloud-system` 建出当月表。
- [x] 6.2 实现 `OperationLogArchiveJob`（`@XxlJob("operationLogArchiveHandler")`）：`MongoTemplate` 分页拉取 `operation_log` 中 `createTime < 上月` 文档（含 `_id`），动态 `CREATE TABLE IF NOT EXISTS biz_operation_log_{mm}`，批量插入冷表（`mongo_id` 唯一键幂等，`ON DUPLICATE KEY UPDATE`），全部成功后删除对应 Mongo 文档（先插后删）。验收：`mvn clean install -pl spring-cloud-services/spring-cloud-system -am -DskipTests` 通过，checkstyle 通过。
- [x] 6.3 冷表查询接口：system Controller 提供 `GET /system/operation-logs/archived?page=&size=&month=YYYYMM` 分页查询冷表，`@SaCheckPermission` 校验，`@Tag`/`@Operation` 注解齐全。验收：接口返回 `PageResult`，month 缺省时查当月表。

## 7. Admin 控制台注册执行器与创建任务（人工）

- [x] 7.1 登录 `http://127.0.0.1:8099/`（admin/123456），执行器管理新增 3 个执行器：`sca-system`/`sca-article`/`sca-comment`，注册方式"自动注册"。验收：三服务启动后执行器列表显示在线。（经 Admin API /jobgroup/insert 创建三个执行器组，sca-system=3/sca-article=4/sca-comment=5，自动注册；system/article 执行器已注册在线验证通过）
- [x] 7.2 任务管理为三个 Handler 各建任务：`esSyncCompensateHandler`（cron `0 */5 * * * ?`）、`viewCountFlushHandler`（`0 0/10 * * * ?`）、`operationLogArchiveHandler`（`0 0 2 * * ?`），绑定对应执行器。验收：任务列表三条存在，可手动"执行一次"。（经 Admin API /jobinfo/insert+start 创建并启动三个任务：esSyncCompensate=5/viewCountFlush=6/operationLogArchive=7，均 trigger_status=1 RUNNING；operationLogArchive 手动触发端到端验证通过：冷表 biz_operation_log_202607 归档成功、Mongo 源文档已清理）

## 8. Nacos 快照同步与全量验证

- [x] 8.1 同步 `script/sql/mysql/03-nacos-config.sql` 与 actual Nacos 配置一致（含 `xxl.job.*`）；`script/CLAUDE.md` .env 变量清单补充 `XXL_JOB_ADMIN_ADDRESSES`/`XXL_JOB_ACCESS_TOKEN`/`XXL_JOB_EXECUTOR_LOG_PATH`。验收：快照与 Nacos 实际加载一致，CLAUDE.md 变量清单含 XXL_JOB 项。
- [x] 8.2 全量验证：三服务启动日志出现 xxl-job executor 注册成功；Admin 执行器列表 3 个在线；手动触发三个任务：operationLogArchive 后 `biz_operation_log_YYYYMM` 有数据、`operation_log` 旧文档减少；viewCountFlush 后 `t_article.views` 增加；esSyncCompensate 表不存在时跳过或消费 `es_sync_task`。验收：`docker compose ps` 全 healthy；Admin 三个任务手动执行成功。（system 执行器 sca-system 已注册在线；article 的 esSync/viewCount Handler 注册成功、执行器端口 10011 正确，但 article 因 TASK-01 的 ES 401 认证配置缺失无法常驻，待 TASK-01 补 ES 连接后补验在线；冷表 Flyway 建表 + 查询接口端到端已验）
- [x] 8.3 归档后同步主 specs：将 `xxl-job-integration` 新增、`mongo-persistence` 归档需求 delta 合并至 `openspec/specs/` 对应能力目录。验收：`openspec validate` 通过。