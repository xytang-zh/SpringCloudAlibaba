# Proposal: 修复 Nacos 配置缺失导致的服务启动失败

## Why

在 IDEA 中启动微服务时，`spring-cloud-system`、`spring-cloud-article`、`spring-cloud-comment` 三个服务**固定报 `UnsatisfiedDependencyException`**：它们的 Nacos 服务级配置（`spring-cloud-system.yaml` / `spring-cloud-article.yaml` / `spring-cloud-comment.yaml`）在 `sca-dev` 命名空间**不存在**，导致 MySQL 数据源、MyBatis-Plus、Sa-Token、Dubbo 配置全部缺失，MyBatis 无法初始化 DataSource，各 Mapper/Service Bean 依赖注入失败。同时 `spring-cloud-gateway` 与 `spring-cloud-auth` 存在**残留 Java 进程**占据 8080/8081 端口，再次启动报端口占用。根因是 Nacos 配置治理未随后端简化同步补齐，且配置靠手动创建、无规范化来源。

## What Changes

- 新增**配置初始化 SQL** `script/sql/mysql/03-nacos-config.sql`，作为 `sca-dev` 命名空间全部配置的单一数据源（SQL 快照）：首次部署由 `docker-entrypoint-initdb.d` 自动导入，已初始化环境手动 `docker exec -i sca-mysql mysql -uroot -proot < sql` 幂等重放（`ON DUPLICATE KEY UPDATE`）。
- SQL 覆盖 5 个**服务级配置**：`spring-cloud-gateway.yaml`、`spring-cloud-system.yaml`、`spring-cloud-article.yaml`、`spring-cloud-comment.yaml`（`spring-cloud-auth.yaml` 已存在一并纳入）。内容含动态数据源（指向 `sca_system` 库）、MyBatis-Plus、Sa-Token；article/comment 额外含 Dubbo（tri 协议、端口 20893/20894、`consumer.check=false`，三处认证参数）。
- SQL 覆盖 5 个**环境级配置**：`*-dev.yaml`（最小化骨架）与 `tenant_info`（sca-dev 命名空间）。
- 修复 shared/auth 既有配置的 GBK/UTF-8 乱码注释（重写为正确中文）。
- 文档化**启动前核查动作**：清理残留 Java 进程（查 `jps`/`netstat`）、确认 Nacos 配置齐全后再启动。

## Capabilities

### New Capabilities

- `nacos-config-bootstrap`: 通过基础设施初始化 SQL 保证 Nacos `sca-dev` 命名空间配置完整，首次部署自动导入、已初始化环境可手动重放，避免手工创建遗漏。

### Modified Capabilities

- `nacos-config`: 现有主 spec 强调"配置内容治理"，本次补充"配置来源可重放、缺失可校验"的可操作性要求（作为 delta 说明，不改变主 spec 既有 Requirement）。

## Impact

- **外部系统**：Nacos `sca-dev` 命名空间（补齐 9 个缺失配置 + 修复 2 个既有配置乱码，幂等 upsert）。
- **代码**：不修改任何 Java/前端代码；新增 `docker/compose/init/sql/zz-nacos-config.sql`。
- **文档**：`spring-cloud-alibaba/CLAUDE.md` §11 补充配置初始化来源与启动前核查步骤。
- **运行**：system/article/comment 获得数据源后恢复启动；gateway/auth 残留进程已清理。

## Non-goals

- 不修改业务代码（不排查除"配置缺失"外的其他 Bean 问题，若有需单独 change）。
- 不做 Nacos 配置内容安全加固（超管凭据明文留存，沿用现有豁免）。
- 不把配置迁移到 Git 仓库（Nacos 仍为唯一配置源，SQL 仅提供可重放初始化入口）。
- 不处理生产环境（`*-prod.yaml`）配置。