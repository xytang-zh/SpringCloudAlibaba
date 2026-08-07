## 1. init 目录结构调整（迁移存量脚本）

- [x] 1.1 `git mv` 现有 4 个 MySQL 初始化脚本到 `script/sql/init/mysql/`（02/03/04 内容不变；**01-nacos-db.sql 修复为 01-nacos-db.sh**，用环境变量注入密码——原占位符 `__NACOS_DB_PASSWORD__` 在 docker-entrypoint-initdb.d 阶段不会被替换，导致清卷重建后 nacos 连接被拒）
- [x] 1.2 更新 `script/sql/init/mysql/` 下脚本头部注释，注明新挂载路径（MySQL `docker-entrypoint-initdb.d`）与执行顺序
- [x] 1.3 更新 `script/CLAUDE.md` §1 目录布局与 §4 SQL 说明，反映 `init/mysql|postgres|mongodb` 结构（验收：文档与目录一致）

## 2. 新增初始化脚本

- [x] 2.1 新增 `script/sql/init/mysql/05-xxl-job.sql`：从 XXL-JOB 3.4.2 官方 `tables_xxl_job.sql` 摘取，`CREATE DATABASE xxl_job` + 8 张调度表（xxl_job_group/registry/info/logglue/log/log_report/lock/user）（验收：`grep -c "CREATE TABLE"` = 8）
- [x] 2.2 新增 `script/sql/init/postgres/01-comment-postgres.sql`：PG 方言建 `sca_comment` 库 + `t_comment`/`t_comment_like`，字段对齐 comment 服务 V1.0.0，`t_comment_like` 含 `(comment_id, user_id)` 唯一约束（验收：可由 `psql` 在纯净 PG 执行成功）
- [x] 2.3 新增 `script/sql/init/mongodb/01-init-collections.js`：`db.getSiblingDB('sca_log')` 下 `createCollection` + `createIndex` 定义 operation_log / behavior_trace / article_draft 三集合，字段与索引对齐 mongodb-collections spec（验收：`mongosh` 中 `show collections` 返回 3 个）

## 3. docker-compose 编排（script/compose/docker-compose.yml）

- [x] 3.1 新增 `postgres` 服务：`postgres:18`，端口 `127.0.0.1:5432:5432`，挂载 `../sql/init/postgres:/docker-entrypoint-initdb.d:ro`、命名卷 pg-data，`POSTGRES_PASSWORD` 取自 .env，healthcheck `pg_isready`（验收：`docker compose config` 通过）
- [x] 3.2 新增 `script/compose/es/Dockerfile`：`FROM docker.elastic.co/elasticsearch/elasticsearch:8.19.19` + `RUN elasticsearch-plugin install --batch https://get.infini.cloud/elasticsearch/analysis-ik/8.19.19`，ik 版本号与 ES 一致（验收：镜像构建成功，`docker run` 后 `plugins` 含 analysis-ik）
- [x] 3.3 新增 `elasticsearch` 服务：build 上述 Dockerfile，`discovery.type=single-node`，`xpack.security.enabled=true` + `ELASTIC_PASSWORD`（.env）+ `xpack.security.http.ssl.enabled=false`，端口 `127.0.0.1:9200:9200`/`9300:9300`，命名卷 es-data、healthcheck `curl` 到 `_cluster/health`（验收：`docker compose ps` 显示 healthy）
- [x] 3.4 新增 `mongodb` 服务：`mongo:8`，端口 `127.0.0.1:27017:27017`，挂载 `../sql/init/mongodb:/docker-entrypoint-initdb.d:ro`、命名卷 mongo-data，`MONGO_INITDB_ROOT_USERNAME/PASSWORD`（.env），healthcheck `mongosh ping`（验收：`docker compose config` 通过）
- [x] 3.5 新增 `xxl-job` 服务：`xuxueli/xxl-job-admin:3.4.2`，端口 `127.0.0.1:8099:8099`，`PARAMS` 注入 `--spring.datasource.url=jdbc:mysql://mysql:3306/xxl_job?...` 与账号密码、`depends_on` mysql healthy（验收：容器启动后 `8099/xxl-job-admin` 可访问、admin/123456 可登录）
- [x] 3.6 调整 `mysql` 服务挂载路径为 `../sql/init/mysql:/docker-entrypoint-initdb.d:ro`，并把 `xxl_job` 库纳入初始化（验收：`docker compose config` 挂载路径正确）
- [x] 3.7 在 `volumes:` 段补充 pg-data / es-data / mongo-data / xxl-job-logs 命名卷声明（验收：`docker compose config` 无 warning）

## 4. 凭据与配置

- [x] 4.1 扩展 `script/compose/.env`：新增 `POSTGRES_PASSWORD`、`ELASTIC_PASSWORD`、`MONGO_INITDB_ROOT_PASSWORD` 等占位，保持 git ignored（验收：`git status` 不跟踪 .env）
- [x] 4.2 在 `script/CLAUDE.md` 新增"所需 .env 变量清单"表，列出新增中间件的密码类变量与默认值（验收：文档含完整变量清单）

## 5. 文档同步

- [x] 5.1 更新 `script/CLAUDE.md`：组件清单（端口表）加入 PG/ES/MongoDB/XXL-JOB，命令与初始化说明反映 7 件套（验收：与 compose 实际端口一致）
- [x] 5.2 核对根 `CLAUDE.md` §5.3 端口表与 `docs/07-部署与DevOps.md`，如有缺项补齐 PG/ES/MongoDB/XXL-JOB（验收：端口表与 compose 一致）
- [x] 5.3 在 `docs/07-部署与DevOps.md` 补充 7 件套一键启动、清卷重初始化（`down -v`）与各中间件验证命令（验收：按文档可复现启动）

## 6. 验证

- [x] 6.1 `docker compose -f script/compose/docker-compose.yml config` 无语法错误（验收：命令 exit 0）
- [x] 6.2 `docker compose down -v && docker compose up -d` 后 `docker compose ps` 七服务均 healthy（验收：无 unhealthy；实际 6 healthy + xxl-job Up，postgres 18 挂载点修正为 `/var/lib/postgresql`）
- [x] 6.3 验证 PG 评论库：`psql` 查询 `sca_comment` 库存在 `t_comment`/`t_comment_like`（验收：表存在，无 MySQL 私有语法报错）
- [x] 6.4 验证 MongoDB：`mongosh` 显示 `sca_log` 下三集合（验收：operation_log/behavior_trace/article_draft 存在）
- [x] 6.5 验证 XXL-JOB：MySQL `xxl_job` 库 8 表存在，`http://127.0.0.1:8099/` 登录页 200（验收：8 表 + 登录成功；3.4.2 context-path 为 `/` 而非 `/xxl-job-admin`）
- [x] 6.6 验证 ik 分词：`_analyze` 返回 `['博客', '全文', '检索']`（验收：返回含"博客"/"全文"/"检索"等词元）