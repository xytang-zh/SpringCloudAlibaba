## 1. 编排与数据目录

- [x] 1.1 修改 `script/docker/docker-compose.yml`：8 个服务 `container_name` 前缀 `sca-` → `blog-`，顶层 `name: sca-infra` → `blog-basis`。验收：`grep -n "container_name\|name:" docker-compose.yml` 无 `sca-`，`name` 为 `blog-basis`
- [x] 1.2 修改 `script/docker/docker-compose.yml`：mysql/redis/postgres/elasticsearch/mongodb/minio/nacos/xxl-job 数据卷从命名卷改 bind mount `../data/{服务名}/`，删除 `volumes:` 命名卷声明。验收：`docker compose -f script/docker/docker-compose.yml config` 通过且各服务 volumes 指向 `../data/*`
- [x] 1.3 更新 `.gitignore`：新增 `script/docker/data/`。验收：`git check-ignore script/docker/data/mysql` 命中
- [x] 1.4 更新 `script/docker/data/README.md`：说明各数据目录用途、初始化触发条件（删目录重建卷）、blob 忽略。验收：README 与实际 data 目录一一对应

## 2. MySQL init 脚本重组

- [x] 2.1 新建 `script/sql/mysql/04-sca-system-tables.sql`：system_* 四表 + 三角色/菜单种子（`USE \`spring-cloud-system\``），内容取自 system 服务原 Flyway `V1.0.0`。验收：脚本在 spring-cloud-system 库建出 system_user/system_role/system_menu/system_role_menu
- [x] 2.2 新建 `script/sql/mysql/05-sca-blog-tables.sql`：blog_* 十表（`USE \`spring-cloud-blog\``），内容取自 blog 服务原 MySQL Flyway `V1.0.0__init_blog_tables.sql`。验收：脚本在 spring-cloud-blog 库建出 10 张 blog_* 表
- [x] 2.3 新建 `script/sql/mysql/07-sca-seed.sql`：业务种子数据（用户/文章/专栏/互动，跨两库 `USE` 切换），内容取自现有 `seed.sql`。验收：脚本执行后 system_user 含 5 用户、blog_article 含 12 文章
- [x] 2.4 删除旧 `script/sql/mysql/seed.sql`（数据并入 07）并更新 `script/sql/mysql/01-nacos-db.sh` 注释（建库职责）。验收：`script/sql/mysql/` 下自动脚本为 01-07 连续编号
- [x] 2.5 更新 `script/docker/docker-compose.yml` mysql 服务逐文件挂载列表：加入 `04-sca-system-tables.sql`、`05-sca-blog-tables.sql`、`07-sca-seed.sql`。验收：compose config 中 mysql volumes 与 `script/sql/mysql/` 自动脚本一一对应

## 3. PostgreSQL init 脚本重组

- [x] 3.1 重命名 `script/sql/postgres/01-spring-cloud-comment.sql` → `01-spring-cloud-blog.sql`：`CREATE DATABASE "spring-cloud-blog"`（双引号）+ `\connect "spring-cloud-blog"` 后建 blog_comment/blog_comment_like/blog_es_sync_task 三表。验收：PG 首次启动后存在 spring-cloud-blog 库及三表
- [x] 3.2 更新 blog 服务 Nacos 配置 comment 数据源 URL：`sca_comment`/`spring-cloud-comment` → `spring-cloud-blog`。验收：`grep "spring-cloud-blog" 03-nacos-config.sql` 命中 comment URL

## 4. MongoDB init 脚本拆库

- [x] 4.1 重写 `script/sql/mongodb/01-init-collections.js`：建 `spring-cloud-common`（common_operation_log/common_behavior_trace）与 `spring-cloud-blog`（blog_article_draft/blog_article_browse_history）两库四集合及索引。验收：Mongo 首次启动后两库四集合就位，无 sca_log
- [x] 4.2 更新 `spring-cloud-common-mongo` 文档类 `@Document` 集合名：OperationLogDoc→common_operation_log、BehaviorTraceDoc→common_behavior_trace、ArticleDraftDoc→blog_article_draft、ArticleBrowseHistoryDoc→blog_article_browse_history。验收：`grep -n "@Document" spring-cloud-common-mongo/src` 为新集合名

## 5. Nacos 配置更新

- [x] 5.1 修改 `script/sql/mysql/03-nacos-config.sql`：auth/system/b blog 三处 mongo URI 目标库改为 `spring-cloud-common`（auth/system）与 `spring-cloud-blog`（blog）。验收：`grep "27017/spring-cloud" 03-nacos-config.sql` 命中 3 处
- [x] 5.2 修改 `script/sql/mysql/03-nacos-config.sql` system 配置：移除 `flyway.*` 配置项并设 `flyway.enabled=false`。验收：`grep -c "flyway" 03-nacos-config.sql` 中 system 段无 flyway

## 6. 后端停 Flyway 与 Mongo 文档

- [x] 6.1 `spring-cloud-system`：POM 移除 flyway 依赖、删除 `src/main/resources/db/migration/`、Nacos 中 flyway 配置已由 5.2 移除。验收：`grep -r "flyway" spring-cloud-system/pom.xml` 无；`db/migration` 目录不存在
- [x] 6.2 `spring-cloud-blog`：删除 `src/main/resources/db/migration/` 与 `config/BlogFlywayConfig.java`。验收：`grep -rn "BlogFlywayConfig\|db/migration" spring-cloud-blog/src` 无
- [x] 6.3 `spring-cloud-common-mongo`：`MongoLogWriter` 方法与 `OperationLogArchiveJob`/`AuthServiceImpl` 注释中的集合名/库名同步新名。验收：`grep -rn "sca_log\|operation_log\|behavior_trace\|article_draft" spring-cloud-alibaba/spring-cloud-*` 仅命中新名（common_*/blog_*）
- [x] 6.4 `spring-cloud-auth`/`spring-cloud-blog`：确认 mongo 连接目标（auth 连 spring-cloud-common、blog 连 spring-cloud-blog），必要时调整 `MongoLogWriter` 写入目标。验收：`mvn -q compile -DskipTests -Dcheckstyle.skip=true -pl spring-cloud-common/spring-cloud-common-mongo,spring-cloud-auth,spring-cloud-services/spring-cloud-blog,spring-cloud-services/spring-cloud-system -am` 通过

## 7. 文档同步

- [x] 7.1 更新 `script/CLAUDE.md`：容器名 `sca-`→`blog-`、建表职责（docker 管理）、seed 并入 init、data 目录说明。验收：`grep "sca-\|sca_log\|sca_comment\|flyway" script/CLAUDE.md` 无过时引用
- [x] 7.2 更新仓库根 `CLAUDE.md` 与 `spring-cloud-alibaba/CLAUDE.md`/子模块 CLAUDE.md：端口表/容器名/库名/Flyway 说明。验收：`grep -rn "sca-mysql\|sca_comment\|sca_log\|flyway" *.md spring-cloud-alibaba/**/CLAUDE.md` 无业务残留

## 8. 重建与验收

- [x] 8.1 删除 `script/docker/data/` 下全部数据目录，`docker compose -f script/docker/docker-compose.yml up -d` 清卷重建。验收：容器命名 `blog-*`、stack `blog-basis`，全部 healthy
- [x] 8.2 校验数据库：MySQL 三库（nacos/spring-cloud-system/spring-cloud-blog/xxl_job）表齐全、PG spring-cloud-blog 三表、Mongo 两库四集合、种子数据就位。验收：`docker exec blog-mysql mysql ... SHOW TABLES`、`blog-postgres psql \dt`、`blog-mongodb mongosh` 各库集合
- [x] 8.3 启动 auth/system/gateway/blog 服务，确认无 Flyway 迁移、连接新库/新 Mongo 正常。验收：各服务启动日志无 Flyway、无表不存在错误，`/api/auth/login` 用 admin 登录 200