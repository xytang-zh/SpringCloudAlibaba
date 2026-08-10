## ADDED Requirements

### Requirement: 容器命名与编排栈

所有容器 `container_name` SHALL 以前缀 `blog-` 命名（如 `blog-mysql`、`blog-redis`、`blog-postgres`、`blog-elasticsearch`、`blog-mongodb`、`blog-nacos`、`blog-xxl-job`、`blog-minio`），不再使用 `sca-` 前缀；compose 顶层 `name` SHALL 为 `blog-basis`（不再为 `sca-infra`）。服务间网络互访 SHALL 仍经 compose 服务名（如 `mysql`、`redis`）而非容器名，容器名仅用于宿主侧 `docker exec` 等运维操作。

#### Scenario: 容器名与 stack 名合规

- **WHEN** 检查 `script/docker/docker-compose.yml` 的 `container_name` 与顶层 `name`
- **THEN** 所有 `container_name` 以 `blog-` 开头，顶层 `name` 为 `blog-basis`，不存在 `sca-` 前缀容器名

## MODIFIED Requirements

### Requirement: 基础设施一键编排

`script/docker/docker-compose.yml` SHALL 编排 MySQL、Redis、Nacos、PostgreSQL、Elasticsearch、MongoDB、XXL-JOB Admin、MinIO 服务；在仓库根执行 `docker compose -f script/docker/docker-compose.yml up -d` SHALL 能启动全部服务，各服务对外端口 SHALL 与仓库根 CLAUDE.md §5.3 端口表一致。

#### Scenario: 一键启动全部服务

- **WHEN** 在仓库根执行 `docker compose -f script/docker/docker-compose.yml up -d`
- **THEN** 全部服务容器按定义创建并启动，端口与 CLAUDE.md §5.3 端口表一致，容器名均为 `blog-` 前缀

#### Scenario: 存量服务不受影响

- **WHEN** 检查 MySQL/Redis/Nacos 服务的定义
- **THEN** 其镜像、端口、挂载与先前配置保持一致，仅容器名与数据卷路径变化，不破坏既有初始化流程

### Requirement: 有状态服务数据落盘

MySQL、Redis、PostgreSQL、Elasticsearch、MongoDB、MinIO、Nacos、XXL-JOB 等有状态服务 SHALL 将运行时数据持久化到 `script/docker/data/{服务名}/` 目录（bind mount），替代 Docker 命名卷；容器重建 SHALL 不丢失数据。`script/docker/data/` SHALL 被 `.gitignore` 忽略，不进入版本库，并配套 README 说明目录用途。

#### Scenario: 数据落盘目录

- **WHEN** 检查 `script/docker/docker-compose.yml` 各服务 `volumes` 与 `script/docker/data/`
- **THEN** 有状态服务挂载到 `script/docker/data/{服务名}/`，数据目录存在且不被 git 跟踪

#### Scenario: 重建容器数据保留

- **WHEN** 执行 `docker compose down` 后再次 `docker compose up -d`（不清 data 目录）
- **THEN** Nacos 配置、XXL-JOB 调度数据、各数据库数据均保留

#### Scenario: 清卷重建可重初始化

- **WHEN** 删除 `script/docker/data/` 下某服务目录后重启该容器
- **THEN** 容器重新执行 `docker-entrypoint-initdb.d` 初始化脚本，数据库/集合重建完成