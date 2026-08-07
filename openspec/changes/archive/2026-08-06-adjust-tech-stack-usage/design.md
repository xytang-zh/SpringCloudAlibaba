## Context

当前 `script/compose/docker-compose.yml` 仅编排 MySQL/Redis/Nacos 三件；`script/sql/init/` 平铺 4 个 MySQL 初始化脚本。按《技术栈调整.md》推荐方案 A，需让 PostgreSQL 承接评论库、MongoDB 承接日志/埋点/草稿箱、ES 承接全文检索、XXL-JOB 承接调度，本次仅把基础设施层就位，后端/前端代码与 Nacos 业务配置均不改动（见 proposal.md - Non-goals）。

```
前端 / 网关 8080
        │
   /api/article │ /api/comment
        ▼              ▼
  article(8093)       comment(8094)
        │              │
   MySQL 主库  │   PostgreSQL
 (文章/系统/RBAC)│  (评论 sca_comment)
        │              │
        │──XXL-JOB──▶  │
        │  增量同步/回写/日志归档
        ▼              ▼
   Elasticsearch(ik)   MongoDB
   (全文检索索引)      (日志/埋点/草稿箱)
```

## Goals / Non-Goals

**Goals**
- compose 一键编排 7 件套，端口/健康检查/持久化/凭据对齐 CLAUDE.md §5.3
- PG 评论库、MongoDB 三集合、XXL-JOB 调度库、ES+ik 均随容器首次启动自动初始化
- `script/sql/init/` 按目标中间件分子目录，各容器只执行属于自己的脚本

**Non-Goals**
- 不切换后端数据源、不改 MyBatis 多数据源/`03-nacos-config.sql`、不实现 ES 同步/XXL-JOB 任务
- 不迁移存量数据、不新增 MinIO/Sentinel/TDengine/KKFileView

## Decisions

### D1: 版本选型（2026-08 时点，联网查证）

| 组件 | 版本 | 依据 |
|------|------|------|
| PostgreSQL | `postgres:18`（18.4） | PG 官方 versions.json 最新 supported major=18 |
| MongoDB | `mongo:8`（8.0 线） | 满足项目规划 7.0+；8.0 为 2024-10 稳定版，落地用 `docker pull mongo:8` 确认最新小版本 |
| Elasticsearch | `elasticsearch:8.X`（8.15+） | 后端 Spring Data ES 对 8.x 支持最成熟；最新 major 9.5.0 兼容性待 context7 确认，故锁定 8.x |
| ik 分词 | `analysis-ik/{ES版本号}`（ik 版本号对齐 ES） | INFINI Lab 官方 README：`elasticsearch-plugin install https://get.infini.cloud/elasticsearch/analysis-ik/{版本}`，版本须与 ES 一致 |
| XXL-JOB | `xuxueli/xxl-job-admin:3.4.2` | GitHub latest release（2026-06-19） |

> ES 8.x 具体小版本 + Spring Data ES 兼容性属落地前确认项：用 `mvn dependency:tree` + context7 核对 `spring-data-elasticsearch` 支持的 ES 版本后锁定镜像 tag。

### D2: init 目录按目标中间件分子目录

现状 `script/sql/init/` 平铺 01-04（MySQL 专用），若新增 PG/MongoDB 脚本继续平铺，MySQL 首次启动会执行 PG 方言脚本而失败。故按目标容器分子目录，各挂载各的：

```
script/sql/init/
├── mysql/            # → MySQL docker-entrypoint-initdb.d
│   ├── 01-nacos-db.sql
│   ├── 02-nacos-schema.sql
│   ├── 03-nacos-config.sql   # 内容不动，仅迁移路径
│   ├── 04-sca-system.sql
│   └── 05-xxl-job.sql        # 新增：XXL-JOB 官方 8 表
├── postgres/         # → PG docker-entrypoint-initdb.d
│   └── 01-comment-postgres.sql   # 新增：评论库建库建表
└── mongodb/          # → Mongo docker-entrypoint-initdb.d
    └── 01-init-collections.js    # 新增：sca_log 三集合
```

- 替代方案：init 平铺 + 用 `NN-` 继续区分 → 被否，MySQL entrypoint 会执行 PG/JS 脚本。
- 路径迁移为存量文件移动（`git mv`），内容除头部注释外不变。

### D3: ES ik 插件安装——自定义 Dockerfile

ES 官方镜像插件需在镜像层安装，选 `script/compose/es/Dockerfile` 构建含 ik 的镜像：

```dockerfile
FROM docker.elastic.co/elasticsearch/elasticsearch:8.15.4
RUN bin/elasticsearch-plugin install --batch \
    https://get.infini.cloud/elasticsearch/analysis-ik/8.15.4
```

- 替代方案：init 容器向共享卷装插件 → 被否，插件装于卷但 ES 进程启动时机不可控，可靠性差。
- IK 词典文件（`IKAnalyzer.cfg.xml`、自定义词典）留待后续挂载，本次仅装插件。

### D4: ES 开发环境安全配置

单节点开发环境 `discovery.type=single-node`；开启认证（`xpack.security.enabled=true`）并设置 `ELASTIC_PASSWORD`（存于 `.env`），同时关闭 HTTPS（`xpack.security.http.ssl.enabled=false`），使后端可用 http + 密码连接，且端口仅 `127.0.0.1` 回环暴露。

- 与 Nacos 认证策略一致（项目安全基线），避免裸 ES 无认证。

### D5: XXL-JOB 复用 MySQL 持久化

`05-xxl-job.sql` 从官方 `tables_xxl_job.sql`（3.4.2）摘取，含 8 表（`xxl_job_group/registry/info/logglue/log/log_report/lock/user`），随 MySQL 首次启动入库。Admin 容器 `PARAMS` 传入数据源指向 `mysql:3306/xxl_job`，端口 8099，默认账号 admin/123456。

### D6: MongoDB 集合与凭据

- `01-init-collections.js` 用 `db.createCollection` + `createIndex` 定义 `sca_log` 库下 `operation_log`/`behavior_trace`/`article_draft` 三集合（字段见 mongodb-collections spec）。
- 开发环境开启简单认证：`MONGO_INITDB_ROOT_USERNAME/PASSWORD`（存 `.env`），仅回环暴露。

### D7: .env 凭据扩展

`.env` 新增 `POSTGRES_PASSWORD`、`ELASTIC_PASSWORD`、`MONGO_INITDB_ROOT_PASSWORD` 等；`docker-compose.yml` 用 `${VAR:?必须在 .env 设置}` 强制缺失即报错。`.env` 保持 git ignored（含 Nacos 已有密钥）。

## Risks / Trade-offs

- [init 目录迁移破坏既有环境：`docker compose up -d` 对已初始化卷不重放脚本] → 文档化迁移步骤：先 `docker compose down -v` 清卷重建；Nacos 配置快照可 `docker exec` 手动重放幂等脚本。
- [ES 8.x 与 Spring Data ES 版本兼容性不确定] → 落地前用 context7/mvn 核对，锁定镜像 tag；es 8.x 小版本升级便利。
- [MongoDB `mongo:8` 具体小版本与后端驱动兼容（Spring Data MongoDB）] → 用 `mongo:8` 大版本线，落地时 context7 确认 Spring Boot 3.5 支持。
- [ES/XXL-JOB 增加内存占用（各 ~512MB-1GB）] → 开发机 JVM heap 限制 + 单节点，不启用副本。
- [ik 版本号需与 ES 完全一致，错配导致插件加载失败] → Dockerfile 内版本号集中为 ARG，README 注明同步更新。

## Migration Plan

1. `git mv` 现有 4 个 init 脚本到 `script/sql/init/mysql/`
2. 新增 `05-xxl-job.sql`、`postgres/01-comment-postgres.sql`、`mongodb/01-init-collections.js`
3. 重写 `docker-compose.yml` 新增 4 服务 + 调整挂载路径与卷
4. 扩展 `.env` 凭据；更新 `script/CLAUDE.md`、根 `CLAUDE.md` §5.3、`docs/07`
5. 验证：`docker compose down -v && docker compose up -d`，逐项确认 7 服务 healthy、PG 评论表、Mongo 三集合、xxl_job 8 表、ik 分词

回滚：`git checkout` 还原 compose/脚本，`docker compose down -v` 清卷即可回到三件套基线。

## Open Questions

- ES 8.x 具体小版本（8.15/8.17）与 ik 对应版本，待 Spring Data ES 兼容性确认后锁定——不影响 spec 与任务拆解。
- MongoDB 是否需开启副本集（生产姿势）——开发环境单节点即可，延后。