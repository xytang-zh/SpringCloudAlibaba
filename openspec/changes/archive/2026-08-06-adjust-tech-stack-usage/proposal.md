## Why

当前 docker-compose 仅编排 MySQL/Redis/Nacos 三件，但项目 CLAUDE.md 已规划 PostgreSQL/Elasticsearch/MongoDB/XXL-JOB 等中间件；且按《技术栈调整.md》推荐方案 A，文章应落位 MySQL 主库、评论应落位 PostgreSQL、MongoDB 应承担日志/埋点/草稿箱而非文章主存储。本次先把基础设施层就位，让每个技术栈"用对位置"，为后续后端代码切换铺路。

## What Changes

- `script/compose/docker-compose.yml` 新增 **PostgreSQL**(5432)、**Elasticsearch**(9200/9300)、**MongoDB**(27017)、**XXL-JOB Admin**(8099) 四个服务，与现有 MySQL/Redis/Nacos 组成 7 件套一键编排
- 新增 PG 评论建表脚本（PG 方言，对齐 comment 服务 `t_comment`/`t_comment_like` 结构），挂载到 PG 容器 `docker-entrypoint-initdb.d`
- 新增 MongoDB 初始化脚本，定义**操作日志**、**行为埋点**、**文章草稿箱**三个集合
- 新增 XXL-JOB 调度库初始化（复用 MySQL 容器，`xxl_job` 库）
- Elasticsearch 配置 **ik 中文分词插件**（版本随 ES 8.x 对齐）
- 同步更新 `script/CLAUDE.md` 组件清单、根 `CLAUDE.md` §5.3 端口表、`docs/07-部署与DevOps.md`
- 更新 `script/sql/init/` 排序契约（前缀由 01-04 扩展，新增脚本作用于 PG/MongoDB 各自的初始化目录）

**不做**（Non-goals）：后端 comment 服务数据源切换、MyBatis 多数据源配置、Nacos 业务配置（`03-nacos-config.sql`）均不改动——这些属后端代码变更，留待后续独立 change。

## Capabilities

### New Capabilities
- `infra-orchestration`: 基础设施 7 件套（MySQL/Redis/Nacos/PostgreSQL/Elasticsearch/MongoDB/XXL-JOB）的 compose 编排契约——端口、健康检查、持久化、初始化挂载与凭据
- `comment-postgres`: 评论数据落位 PostgreSQL 的建表契约——`t_comment`/`t_comment_like` 以 PG 方言初始化，结构对齐 comment 服务
- `mongodb-collections`: MongoDB 操作日志/行为埋点/文章草稿箱三个集合的结构定义与初始化

### Modified Capabilities
- `script-directory`: init 脚本排序契约与 compose 布局扩展——中间件由 3 件扩为 7 件，初始化脚本不再只挂载 MySQL 容器

## Impact

- **基础设施**：`script/compose/docker-compose.yml`、`script/compose/.env`（新增 PG/ES 凭据，保持 git ignored）、`script/sql/init/`（新增 PG/MongoDB/XXL-JOB 脚本）、`script/sql/manual/`（不动）
- **文档**：`script/CLAUDE.md`、根 `CLAUDE.md` §5.3 端口表、`docs/07-部署与DevOps.md`
- **不涉及**：`spring-cloud-alibaba/` 后端代码、`vue-web-ui/` 前端代码、`03-nacos-config.sql` 业务配置