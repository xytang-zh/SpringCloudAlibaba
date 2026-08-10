## Context

见 proposal.md - Why。当前约束：

- compose 在 `script/docker/docker-compose.yml`，8 个 `sca-*` 容器、顶层 `name: sca-infra`、数据用命名卷（mysql-data 等）
- 建表由服务 Flyway 管理：system 默认 Flyway（history `flyway_schema_history_system`）、blog 经 `BlogFlywayConfig` 双 Flyway（MySQL `flyway_schema_history_blog` / PG `flyway_schema_history_comment`）
- 数据源/Mongo URI 全部在 Nacos 配置快照（`03-nacos-config.sql`）；Mongo 三服务 URI 均指向 `sca_log`
- MySQL 官方镜像 initdb 只遍历挂载的直接子文件；PG 镜像 initdb 在 POSTGRES_DB 默认库执行；Mongo 镜像以 root 账号执行 init JS
- 上一变更已确立：库名=模块名（MySQL `spring-cloud-system`/`spring-cloud-blog`、PG `spring-cloud-comment`）、表前缀 system_/blog_、三角色等级模型

目标拓扑（容器均 `blog-*` 前缀，stack `blog-basis`）：

```
┌─────────────────────────── MySQL (blog-mysql) ────────────────────────────┐
│ spring-cloud-system : system_user/system_role/system_menu/...            │
│ spring-cloud-blog   : blog_article/blog_like/blog_follow/...             │
│ nacos / xxl_job                                                          │
└───────────────────────────────────────────────────────────────────────────┘
┌─────────────────────────── PostgreSQL (blog-postgres) ───────────────────┐
│ spring-cloud-blog : blog_comment/blog_comment_like/blog_es_sync_task     │
└───────────────────────────────────────────────────────────────────────────┘
┌─────────────────────────── MongoDB (blog-mongodb) ───────────────────────┐
│ spring-cloud-common : common_operation_log / common_behavior_trace      │
│ spring-cloud-blog   : blog_article_draft / blog_article_browse_history  │
└───────────────────────────────────────────────────────────────────────────┘
┌─────────────────────────── Redis (blog-redis) ───────────────────────────┐
└───────────────────────────────────────────────────────────────────────────┘
```

数据落盘（bind mount）：

```
script/docker/data/
├── mysql/  ├── redis/  ├── postgres/  ├── elasticsearch/
├── mongodb/├── minio/  ├── nacos/     └── xxl-job/
```

## Goals / Non-Goals

**Goals:**
- 库名=服务名（PG 评论库更名 spring-cloud-blog）、Mongo 按公共/业务拆库
- 数据库初始化/建表/种子全部由 docker-initdb 完成，服务停用 Flyway
- 容器名 `blog-*`、stack `blog-basis`、运行时数据落盘 `script/docker/data/{服务名}/`
- 清卷重建后 `docker compose up -d` 即可获得完整可运行环境（无需启动服务建表）

**Non-Goals:**
- 不迁移存量数据（清卷重建）
- 不改业务表结构（仅换建表位置与库归属）
- 不预建按月动态表 `system_operation_log_YYYYMM`（模板表 docker 建，后续月 XXL-JOB 动态建）
- 不处理未编排组件（Sentinel/TDengine/KKFileView）

## Decisions

### D1: MySQL initdb 脚本重组（编号 + 逐文件挂载）

**选择**：`script/sql/mysql/` 重组为 7 个自动脚本，compose 逐文件挂载：

| 序号 | 脚本 | 内容 |
|------|------|------|
| 01 | `01-nacos-db.sh` | 建 `nacos`/`spring-cloud-system`/`spring-cloud-blog` 库（Shell + 反引号） |
| 02 | `02-nacos-schema.sql` | Nacos 表（`USE nacos`） |
| 03 | `03-nacos-config.sql` | Nacos 配置数据（`USE nacos`） |
| 04 | `04-sca-system-tables.sql` | system_* 表 + 三角色/菜单种子（`USE \`spring-cloud-system\``） |
| 05 | `05-sca-blog-tables.sql` | blog_* 表（`USE \`spring-cloud-blog\``） |
| 06 | `06-xxl-job.sql` | xxl_job 库 + 表 |
| 07 | `07-sca-seed.sql` | 业务种子数据（用户/文章/互动，跨两库 `USE` 切换） |

**理由**：官方镜像按文件名升序执行直接子文件；建表脚本从各服务 `db/migration` 移入并固化顺序；种子并入 init 实现一次启动全就绪。

**替代方案**：保留手动 seed —— 违背「初始化全交 Docker」；弃用。

### D2: PG 库改名 + 建表移入

**选择**：`script/sql/postgres/01-spring-cloud-comment.sql` → 重组为 `01-spring-cloud-blog.sql`：`CREATE DATABASE "spring-cloud-blog"`（双引号，PG 连字符）后 `\connect "spring-cloud-blog"` 执行评论三表 DDL。blog 服务 comment 数据源 URL 同步为 `jdbc:postgresql://127.0.0.1:5432/spring-cloud-blog`。

**理由**：PG 评论库与服务名一致（与 MySQL blog 库在各自引擎内同名，无冲突），建表由 docker 完成。

### D3: MongoDB 拆库与文档改名

**选择**：`script/sql/mongodb/01-init-collections.js` 建两库四集合；文档类 `@Document` 与 `MongoLogWriter` 目标集合同步改名：

| 库 | 集合 | 文档类（新集合名） |
|----|------|-------------------|
| `spring-cloud-common` | `common_operation_log` | `OperationLogDoc` |
| `spring-cloud-common` | `common_behavior_trace` | `BehaviorTraceDoc` |
| `spring-cloud-blog` | `blog_article_draft` | `ArticleDraftDoc` |
| `spring-cloud-blog` | `blog_article_browse_history` | `ArticleBrowseHistoryDoc` |

Nacos 三处 mongo URI：auth/system → `.../spring-cloud-common`，blog → `.../spring-cloud-blog`。**理由**：日志/埋点就近写入、跨服务共享放公共库；草稿/浏览历史归 blog。

### D4: 停用 Flyway

**选择**：system 的 Nacos 配置移除 `flyway.*` 并设 `flyway.enabled=false`、POM 移除 flyway 依赖、删除 `db/migration`；blog 删除 `BlogFlywayConfig.java` 与 `db/migration/{mysql,postgres}`（其 `spring.flyway.enabled=false` 已设）。服务启动不再建表。

### D5: 容器与卷改名

**选择**：`container_name` 全部 `sca-*` → `blog-*`；顶层 `name: sca-infra` → `blog-basis`；8 个有状态服务数据卷从命名卷改 bind mount `script/docker/data/{服务名}/`；`.gitignore` 新增 `script/docker/data/`；`docker/data/README.md` 更新说明。服务间经 compose 服务名互访（如 XXL-JOB `jdbc:mysql://mysql:3306/xxl_job`）不受容器名影响。

### D6: 文档与命令同步

根 `CLAUDE.md`、`script/CLAUDE.md`、子模块 CLAUDE.md 中 `sca-*` 容器名、`sca_log`/`sca_comment` 库名、flyway 说明全部同步为 `blog-*`/新库名/docker 管理。

## Risks / Trade-offs

- [清库重建丢数据] → Non-goal 声明；`script/docker/data/` 目录删除即触发重初始化
- [MySQL 与 PG 两个 `spring-cloud-blog` 库易混淆] → 文档与注释显式标注引擎（MySQL/PG），JDBC URL 引擎驱动天然区分
- [服务不再 Flyway 校验表结构，改表需重跑 init] → 改表脚本更新后需清对应 data 目录重建；README 注明
- [compose mysql 逐文件挂载列表漏新脚本] → 实现后 `docker compose config` 校验挂载清单，与 `script/sql/mysql/` 文件一一对应
- [Mongo 文档集合名与 init 脚本不一致导致写入失败] → init 脚本与 `@Document` 集合名同步核对（common_*/blog_*）
- [auth @OperationLog 审计与 behavior_trace 均写 common 库] → auth 单 mongo URI 指向 `spring-cloud-common`，两者同库无冲突

## Migration Plan

1. 改 `script/docker/docker-compose.yml`（容器名/stack/挂载/数据卷 bind mount）+ `.gitignore` + `data/README.md`
2. 重组 `script/sql/mysql/`（01-07）与 `script/sql/postgres/`（建库改名 + 建表）、`script/sql/mongodb/`（拆库）
3. 改 `03-nacos-config.sql`（blog comment URL、三处 mongo URI、system flyway 配置移除）
4. 后端：停 Flyway（system 配置/依赖、blog `BlogFlywayConfig`）、删 `db/migration`、Mongo 文档类与 `MongoLogWriter` 改名
5. 文档同步（CLAUDE.md 各处）
6. 清卷重建：删 `script/docker/data/` → `docker compose up -d` → 校验三库表/集合/种子 → 启动服务验证

**回滚**：git revert + 清 data 重建 + 恢复旧 compose/Nacos 配置。