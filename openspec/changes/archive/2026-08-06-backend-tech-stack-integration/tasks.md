## 0. TASK-01 前置：启用 Flyway（并入本 change）

- [x] 0.1 确认三服务 pom 已含 flyway 依赖：system/article 为 `flyway-core` + `flyway-mysql`，comment 为 `flyway-core` + `flyway-database-postgresql`（版本由 BOM 管）。验收：`grep -n "flyway" spring-cloud-alibaba/spring-cloud-services/spring-cloud-{system,article,comment}/pom.xml` 命中。
- [x] 0.2 comment 服务 `V1.0.0__init_comment_tables.sql` 改写为 PG 方言：`DATETIME`→`TIMESTAMP`、列注释 `COMMENT '...'`→`COMMENT ON COLUMN`、去 `utf8mb4` 表选项、去 `UNIQUE KEY` 改 `CONSTRAINT ... UNIQUE`，对齐 `script/sql/postgres/01-spring-cloud-comment.sql` 写法。验收：`grep -c "COMMENT '\|DATETIME\|utf8mb4"` = 0。
- [x] 0.3 system 服务 `V1.0.0__init_system_tables.sql` admin 初始密码由 BCrypt 改 Argon2id（memory=16384/iterations=3/parallelism=2，与 `script/sql/mysql/seed.sql` 一致）。验收：`grep -n "argon2id"` 命中且无 `$2a$`。
- [x] 0.4 删除 `script/sql/mysql/04-spring-cloud-system.sql` 与 `05-spring-cloud-article.sql`（业务表改由各服务 Flyway 管理）。验收：两文件不存在。
- [x] 0.5 `script/sql/postgres/01-spring-cloud-comment.sql` 精简为只建库（保留 `CREATE DATABASE sca_comment`，删除建表语句）。验收：文件仅含建库，无 `t_comment` 建表。
- [x] 0.6 Nacos 配置（同步 `script/sql/mysql/03-nacos-config.sql` 快照）：system/article 的 yaml 加 `spring.flyway.enabled: true` + `baseline-on-migrate: true`；comment 显式 `spring.flyway.enabled: false`（切 PG 前不启用）。验收：快照中三服务 flyway 配置存在。
- [x] 0.7 验证 system/article 启动 Flyway 建表：`sca_system` 表由迁移脚本建成，admin 用 Argon2id 可登录。验收：启动日志出现 Flyway 迁移成功。

## 1. 基础设施与前置校验

- [x] 1.1 确认 0 组（TASK-01）完成，comment 数据源切换前 Flyway 保持 disabled。验收：0.1~0.7 全部勾选。
- [x] 1.2 确认基础设施就绪：7 件容器 healthy，PG `sca_comment` 为空库，MongoDB `sca_log` 三集合与索引就位。验收：`docker compose -f script/docker/docker-compose.yml ps` 全 healthy；`docker exec -i sca-mongodb mongosh sca_log --eval "db.getCollectionNames()"` 含三集合。

## 2. 新建 spring-cloud-common-mongo 子模块

- [x] 2.1 创建模块骨架：`spring-cloud-common/spring-cloud-common-mongo/pom.xml`（依赖 `spring-boot-starter-data-mongodb` + `spring-cloud-common-core`，不写版本号）；父 POM `spring-cloud-alibaba/pom.xml` dependencyManagement 增加 `spring-cloud-common-mongo`；`spring-cloud-common/pom.xml` `<modules>` 登记。验收：`mvn validate -pl spring-cloud-common/spring-cloud-common-mongo -am` checkstyle 通过。
- [x] 2.2 实现 `MongoAutoConfiguration`：`MongoClient`/`MongoTemplate` 自动装配（`@ConditionalOnClass` + `@ConditionalOnMissingBean`），并声明 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`。验收：模块编译通过，无 Spring 循环依赖。
- [x] 2.3 定义三集合文档 POJO：`OperationLogDoc`（operation_log，`@Indexed(createTime)`）、`BehaviorTraceDoc`（behavior_trace，`@CompoundIndex(eventType+createTime)`）、`ArticleDraftDoc`（article_draft，`@CompoundIndex(authorId+updateTime)`），字段对齐 `openspec/specs/mongodb-collections/spec.md`。验收：注解索引与 `script/sql/mongodb/01-init-collections.js` 一致。
- [x] 2.4 实现 `MongoLogWriter` 通用写入封装（插入 + 索引保障），供业务服务复用。验收：`mvn clean install -pl spring-cloud-common/spring-cloud-common-mongo -am -DskipTests` 全量编译通过。

## 3. comment 服务数据源切换 PostgreSQL

- [x] 3.1 `spring-cloud-comment/pom.xml` 增加 `org.postgresql:postgresql` 驱动（`runtime` scope，不写版本号）。验收：`mvn dependency:tree -pl spring-cloud-services/spring-cloud-comment` 出现 postgresql 驱动。
- [x] 3.2 更新 `spring-cloud-comment.yaml`（Nacos 快照 `script/sql/mysql/03-nacos-config.sql`）：`dynamic.datasource.master` 改为 PG（`org.postgresql.Driver` + `jdbc:postgresql://127.0.0.1:5432/sca_comment` + `${POSTGRES_PASSWORD:postgres}`），`spring.flyway.enabled` 置 `true`。验收：配置文件中无 MySQL 数据源残留。
- [x] 3.3 检查 comment 实体/XML 方言兼容：`CommentMapper.xml` 等无 `IFNULL`/`DATE_FORMAT`/`AUTO_INCREMENT` 等 MySQL 私有语法，有则改标准 SQL（`COALESCE`/`TO_CHAR`）。验收：`grep -rn "IFNULL\|DATE_FORMAT\|AUTO_INCREMENT" spring-cloud-services/spring-cloud-comment/src` 无命中。
- [x] 3.4 启动 comment 服务验证：Flyway 在 `sca_comment` 建出 `t_comment`/`t_comment_like`，评论发表/列表/点赞/删除走 PG。验收：`docker exec -i sca-postgres psql -U postgres -d sca_comment -c '\dt'` 含两张表；调用评论接口正常，`sca_system` 库无评论数据。（Flyway 建表 + 专库专用已验证；CRUD 端到端接口验证并入 6.2 全量验证）

## 4. 操作日志与行为埋点落 MongoDB

- [x] 4.1 `spring-cloud-common-web` 增加 `spring-cloud-common-mongo` 依赖；`OperationLogAspect` 增加异步写入 `operation_log`：`ObjectProvider<MongoLogWriter>` 存在则提交显式配置的 `ThreadPoolTaskExecutor`（禁止 `Executors.newXxx`），不存在则仅本地日志；对密码/Token 等敏感关键字做脱敏。验收：`mvn clean install -pl spring-cloud-common/spring-cloud-common-web -am -DskipTests` 通过，checkstyle 通过。
- [x] 4.2 `spring-cloud-auth` 增加 `spring-cloud-common-mongo` 依赖与 `spring.data.mongodb.uri=${MONGO_URI:mongodb://127.0.0.1:27017/sca_log}` 配置；在登录成功、登出事件写 `behavior_trace`（`eventType=login/logout`，含 `userId`/`ip`/`createTime`）。验收：登录后 `docker exec -i sca-mongodb mongosh sca_log --eval "db.behavior_trace.findOne({eventType:'login'})"` 有记录。
- [x] 4.3 验证操作日志落库：调用带 `@OperationLog` 接口后 `mongosh sca_log --eval "db.operation_log.find().sort({createTime:-1}).limit(1)"` 有文档，且含 `createTime`、脱敏 `params`。（给 AuthController.logout 标注 @OperationLog 验证链路）

## 5. 文章草稿箱迁移 MongoDB

- [x] 5.1 `spring-cloud-article` 增加 `spring-cloud-common-mongo` 依赖与 `spring.data.mongodb.uri` 配置。验收：模块编译通过。
- [x] 5.2 保存/自动保存草稿走 `article_draft`：`ArticleServiceImpl` 中 `status=1` 的创建/更新改为写 MongoDB（`authorId`/`authorName`/`title`/`contentMd`/`categorySlug`/`tagSlugs`/`autoSaveTime`/时间戳），不再写 `t_article` 草稿行。验收：保存草稿后 `docker exec -i sca-mongodb mongosh sca_log --eval "db.article_draft.countDocuments()"` 增加，`t_article` 无 status=1 行。
- [x] 5.3 `GET /articles/my/drafts` 改查 `article_draft`：按 `authorId` 隔离、`updateTime` 倒序分页。验收：不同作者互不可见，列表按更新时间倒序。
- [x] 5.4 `GET /articles/my/{id}` 编辑接口支持从 `article_draft` 读草稿（兜底回退 `t_article`）。验收：草稿可被作者读取编辑。
- [x] 5.5 发布草稿：读 `article_draft` → 写 `t_article`（status=3 正式文章）→ 删除对应草稿文档；文章更新时同步草稿保存。验收：发布后 `t_article` 出现正式文章，`article_draft` 对应文档被移除。
- [x] 5.6 草稿全链路验证：保存→列表→编辑→发布一气呵成，接口契约不变（前端无感）。验收：`GET /my/drafts`、`POST /articles`、`PUT /articles/{id}` 均正常。

## 6. Nacos 快照同步与全量验证

- [x] 6.1 同步 `script/sql/mysql/03-nacos-config.sql`：comment 数据源 PG + `flyway.enabled=true`、article/auth 增加 `spring.data.mongodb.uri`。验收：SQL 中配置内容与各服务实际加载一致。
- [x] 6.2 全量验证：7 件容器 healthy；system/article/comment 启动无数据源/方言报错；评论走 PG；日志/埋点/草稿落 MongoDB；索引与 init 脚本一致。验收：`docker compose ps` 全 healthy；`mongosh sca_log --eval "db.article_draft.getIndexes(); db.operation_log.getIndexes(); db.behavior_trace.getIndexes()"` 与 `01-init-collections.js` 一致。（四服务 UP；xxl-job 运行正常但无 healthcheck，既有 infra 缺口）
- [x] 6.3 归档后同步主 specs：将 `comment-pg-datasource`、`mongo-persistence` delta 合并至 `openspec/specs/` 对应能力目录。验收：`openspec validate` 通过。