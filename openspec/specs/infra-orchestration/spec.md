## Purpose

定义基础设施件套（MySQL/Redis/Nacos/PostgreSQL/Elasticsearch/MongoDB/XXL-JOB/MinIO）的 compose 编排契约，保证单一 compose 文件一键启动全部中间件，容器命名、端口、健康检查、数据落盘、初始化挂载与凭据管理行为一致且可验证。

## Requirements

### Requirement: 容器命名与编排栈

所有容器 `container_name` SHALL 以前缀 `blog-` 命名（如 `blog-mysql`、`blog-redis`、`blog-postgres`、`blog-elasticsearch`、`blog-mongodb`、`blog-nacos`、`blog-xxl-job`、`blog-minio`），不再使用 `sca-` 前缀；compose 顶层 `name` SHALL 为 `blog-basis`。服务间网络互访 SHALL 仍经 compose 服务名（如 `mysql`、`redis`）而非容器名，容器名仅用于宿主侧 `docker exec` 等运维操作。

#### Scenario: 容器名与 stack 名合规

- **WHEN** 检查 `script/docker/docker-compose.yml` 的 `container_name` 与顶层 `name`
- **THEN** 所有 `container_name` 以 `blog-` 开头，顶层 `name` 为 `blog-basis`，不存在 `sca-` 前缀容器名

### Requirement: 基础设施一键编排

`script/docker/docker-compose.yml` SHALL 编排 MySQL、Redis、Nacos、PostgreSQL、Elasticsearch、MongoDB、XXL-JOB Admin、MinIO 服务；在仓库根执行 `docker compose -f script/docker/docker-compose.yml up -d` SHALL 能启动全部服务，各服务对外端口 SHALL 与仓库根 CLAUDE.md §5.3 端口表一致（MySQL 3306、Redis 6379、Nacos 8848/9848、PostgreSQL 5432、Elasticsearch 9200/9300、MongoDB 27017、XXL-JOB 8099、MinIO 9000/9001）。

#### Scenario: 一键启动全部服务

- **WHEN** 在仓库根执行 `docker compose -f script/docker/docker-compose.yml up -d`
- **THEN** 全部服务容器按定义创建并启动，端口与 CLAUDE.md §5.3 端口表一致，容器名均为 `blog-` 前缀

#### Scenario: 存量服务不受影响

- **WHEN** 检查 MySQL/Redis/Nacos 服务的定义
- **THEN** 其镜像、端口、挂载与先前配置保持一致，仅容器名与数据卷路径变化，不破坏既有初始化流程

### Requirement: 服务健康检查

每个服务 SHALL 定义 `healthcheck`；`docker compose ps` 中服务处于 `healthy` 状态才视为就绪，依赖方 SHALL 通过 `depends_on` 的 `condition: service_healthy` 等待前置服务就绪。

#### Scenario: 全部服务 healthy

- **WHEN** 各中间件启动完成后执行 `docker compose -f script/docker/docker-compose.yml ps`
- **THEN** 全部服务均显示 `healthy`，不存在 `unhealthy` 或 `starting` 持久卡住的服务

#### Scenario: 依赖顺序等待

- **WHEN** 检查 compose 中依赖关系
- **THEN** 使用 MySQL 持久化的服务（Nacos、XXL-JOB）通过 `depends_on` 等待 MySQL 先 healthy

### Requirement: 有状态服务数据落盘

MySQL、Redis、PostgreSQL、Elasticsearch、MongoDB、MinIO、Nacos、XXL-JOB 等有状态服务 SHALL 将运行时数据持久化到 `script/docker/data/{服务名}/` 目录（bind mount），替代 Docker 命名卷；容器重建 SHALL 不丢失数据。`script/docker/data/` SHALL 被 `.gitignore` 忽略，不进入版本库，并配套 README 说明目录用途。XXL-JOB 调度数据 SHALL 持久化于 MySQL 的 `xxl_job` 库。

#### Scenario: 数据落盘目录

- **WHEN** 检查 `script/docker/docker-compose.yml` 各服务 `volumes` 与 `script/docker/data/`
- **THEN** 有状态服务挂载到 `script/docker/data/{服务名}/`，数据目录存在且不被 git 跟踪

#### Scenario: 重建容器数据保留

- **WHEN** 执行 `docker compose down` 后再次 `docker compose up -d`（不删 data 目录）
- **THEN** Nacos 配置、XXL-JOB 调度数据、各数据库数据均保留

#### Scenario: 清卷重建可重初始化

- **WHEN** 删除 `script/docker/data/` 下某服务目录后重启该容器
- **THEN** 容器重新执行 `docker-entrypoint-initdb.d` 初始化脚本，数据库/集合重建完成

### Requirement: 凭据内联（学习项目）

中间件敏感凭据（Nacos 认证密钥、PostgreSQL 密码、Elasticsearch 密码等）SHALL 直接内联在 compose 文件与 Nacos 配置快照（`03-nacos-config.sql`）中，保证 clone 后零配置开箱即用（学习项目定位，git 公开可见为明确取舍，清单见 `script/CLAUDE.md` §5）；项目 SHALL 不提供 `.env*` 凭据文件。

#### Scenario: 零配置开箱即用

- **WHEN** 克隆仓库后执行 `docker compose up -d` 并启动各后端服务
- **THEN** 全部中间件凭据由内联值提供，服务正常启动，无任何环境变量或 `.env` 前置要求

#### Scenario: 凭据修改口令

- **WHEN** 修改任一中间件凭据
- **THEN** 同步更新 compose 对应行与 `03-nacos-config.sql` 对应内容（content 变更后重算该 dataId 的 md5），并 `docker compose down -v && up -d` 清卷重建容器生效

### Requirement: Elasticsearch 中文分词

Elasticsearch 服务 SHALL 内置 ik 中文分词插件；对中文文本执行 `_analyze` 时 SHALL 能按 ik 分词器（`ik_smart`/`ik_max_word`）输出中文分词结果。

#### Scenario: ik 分词生效

- **WHEN** 对包含中文的文本调用 `GET <es>/_analyze` 并指定 `analyzer=ik_max_word`
- **THEN** 返回结果包含按中文语义切分的词元（如"博客"、"搜索"），而非按单字切分

### Requirement: XXL-JOB 调度库初始化

XXL-JOB Admin SHALL 使用 MySQL 持久化调度数据；首次启动 SHALL 自动创建并初始化 `xxl_job` 库（含 `xxl_job_info`、`xxl_job_log` 等调度表），Admin 控制台 SHALL 可正常登录与访问。

#### Scenario: xxl_job 库初始表存在

- **WHEN** 检查 MySQL 中 `xxl_job` 库
- **THEN** 存在 XXL-JOB 官方要求的基础表（`xxl_job_info`、`xxl_job_log`、`xxl_job_registry`、`xxl_job_group` 等），Admin 控制台可访问