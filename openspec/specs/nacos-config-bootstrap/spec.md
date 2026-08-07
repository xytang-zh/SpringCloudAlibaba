# nacos-config-bootstrap Specification

## Purpose
为 Nacos `sca-dev` 命名空间提供可重放的配置初始化能力，确保任一微服务启动前配置齐全，避免因手工创建遗漏导致服务启动失败。
## Requirements
### Requirement: 配置可重放初始化

本仓库 MUST 以基础设施初始化 SQL（`docker/compose/init/sql/zz-nacos-config.sql`）作为 `sca-dev` 命名空间全部共享/服务级/环境级配置的单一数据源。该 SQL MUST 在 MySQL 首次初始化时由 `docker-entrypoint-initdb.d` 自动导入，并支持已初始化环境手动重放；对每个 dataId 执行 upsert（`ON DUPLICATE KEY UPDATE`，重复执行无副作用），覆盖全部服务级配置（gateway/system/article/comment/auth）与 5 个环境级配置，且 MUST 一并创建 `sca-dev` 命名空间（`tenant_info`）。配置内容 MUST 与 `spring-cloud-auth.yaml` 的契约一致（dynamic-datasource 主数据源、MyBatis-Plus、Sa-Token），article/comment 额外含 Dubbo 配置（含 Nacos 认证三处参数）。

#### Scenario: 初始化自动导入配置
- **WHEN** MySQL 首次初始化且 `sca-dev` 命名空间缺失若干服务级配置
- **THEN** SQL 创建全部缺失 dataId 与 sca-dev 命名空间，且不破坏已存在数据

#### Scenario: 手动重放幂等
- **WHEN** 对已初始化环境的 nacos 库连续多次执行同一 SQL
- **THEN** 每次执行均成功，`sca-dev` 配置结果一致，无报错

#### Scenario: 敏感值保持占位引用
- **WHEN** 检查 SQL 中配置内容
- **THEN** Nacos 密码、MySQL 密码等敏感值通过 `${VAR:default}` 占位引用，SQL 内不出现明文密钥

### Requirement: 配置完整性可核查

本仓库 MUST 提供配置核查手段（SQL 清单或核查步骤），启动前可确认任一服务的服务级、环境级、共享配置在 `sca-dev` 命名空间均存在。

#### Scenario: 核查结果可读
- **WHEN** 按核查清单对任一服务名核对 Nacos `sca-dev` 命名空间
- **THEN** 能明确列出该服务缺失/已存在的 dataId，缺失项可指引重放初始化 SQL

