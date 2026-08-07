## Purpose

定义基础设施 7 件套（MySQL/Redis/Nacos/PostgreSQL/Elasticsearch/MongoDB/XXL-JOB）的 compose 编排契约，保证单一 compose 文件一键启动全部中间件，端口、健康检查、持久化、初始化挂载与凭据管理行为一致且可验证。

## ADDED Requirements

### Requirement: 基础设施一键编排

`script/compose/docker-compose.yml` SHALL 编排 MySQL、Redis、Nacos、PostgreSQL、Elasticsearch、MongoDB、XXL-JOB Admin 七个服务；在仓库根执行 `docker compose -f script/compose/docker-compose.yml up -d` SHALL 能启动全部服务，各服务对外端口 SHALL 与仓库根 CLAUDE.md §5.3 端口表一致（MySQL 3306、Redis 6379、Nacos 8848/9848、PostgreSQL 5432、Elasticsearch 9200/9300、MongoDB 27017、XXL-JOB 8099）。

#### Scenario: 一键启动全部服务

- **WHEN** 在仓库根执行 `docker compose -f script/compose/docker-compose.yml up -d`
- **THEN** 七个服务容器按定义创建并启动，端口与 CLAUDE.md §5.3 端口表一致

#### Scenario: 存量服务不受影响

- **WHEN** 检查 MySQL/Redis/Nacos 三个存量服务的定义
- **THEN** 其镜像、端口、挂载与现有配置保持一致，不因新增服务而改变端口或破坏既有初始化流程

### Requirement: 服务健康检查

每个服务 SHALL 定义 `healthcheck`；`docker compose ps` 中服务处于 `healthy` 状态才视为就绪，依赖方 SHALL 通过 `depends_on` 的 `condition: service_healthy` 等待前置服务就绪。

#### Scenario: 全部服务 healthy

- **WHEN** 各中间件启动完成后执行 `docker compose -f script/compose/docker-compose.yml ps`
- **THEN** 七个服务均显示 `healthy`，不存在 `unhealthy` 或 `starting` 持久卡住的服务

#### Scenario: 依赖顺序等待

- **WHEN** 检查 compose 中依赖关系
- **THEN** 使用 MySQL 持久化的服务（Nacos、XXL-JOB）通过 `depends_on` 等待 MySQL 先 healthy

### Requirement: 有状态服务持久化

MySQL、Redis、PostgreSQL、Elasticsearch、MongoDB SHALL 使用 Docker 命名卷（named volume）持久化数据；容器重建 SHALL 不丢失数据。XXL-JOB 调度数据 SHALL 持久化于 MySQL 的 `xxl_job` 库。

#### Scenario: 容器重建数据保留

- **WHEN** 执行 `docker compose down` 后再次 `docker compose up -d`（不删除卷）
- **THEN** Nacos 配置、XXL-JOB 调度数据、各数据库数据均保留

### Requirement: 凭据存放于 .env

中间件敏感凭据（Nacos 认证密钥、PostgreSQL 密码、Elasticsearch 密码等）SHALL 存放于 `script/compose/.env`，禁止硬编码在 compose 文件中；`.env` SHALL 保持 git ignored，不进入版本库。

#### Scenario: 凭据不落入版本库

- **WHEN** 检查 `.gitignore` 与 `git status`
- **THEN** `script/compose/.env` 不被 git 跟踪，其中凭据不进入版本库

#### Scenario: 缺失凭据时启动失败

- **WHEN** `.env` 中缺少必需凭据（如 Nacos 密钥）时执行 `docker compose up -d`
- **THEN** compose 以 `?必须在 .env 设置` 形式报错，明确提示缺失项，不静默使用弱默认值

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