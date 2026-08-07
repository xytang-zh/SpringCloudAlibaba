# Design: Nacos 配置初始化 SQL 方案

## Context

现状（见 proposal.md - Why）：`sca-dev` 命名空间仅存 `spring-cloud-shared.yaml` 与 `spring-cloud-auth.yaml`，system/article/comment 缺服务级配置导致启动 `UnsatisfiedDependencyException`。初版曾以 bash 脚本补齐，用户反馈脚本增加启动复杂度，改为 **docker-compose 初始化 SQL** 作为配置单一数据源。

约束：
- Nacos 2.4.3 已开启认证，客户端（含 Dubbo）需显式传递认证参数。
- 数据源契约必须走 `spring.datasource.dynamic.datasource.master`（dynamic-datasource），否则报 `can not find primary datasource`。
- 敏感值（Nacos/MySQL 密码）在配置内容中经 `${VAR:default}` 占位引用。
- `docker-entrypoint-initdb.d` 按文件名排序执行，SQL 须排在 `nacos-mysql-schema.sql` 之后（建表完成后再插配置）。

## Goals / Non-Goals

**Goals**
- 以 `docker/compose/init/sql/zz-nacos-config.sql` 作为 `sca-dev` 全部配置的 SQL 快照，首次部署自动导入、已初始化环境可手动重放（幂等）。
- 配置内容正确（含 Dubbo Nacos 认证三处参数），服务启动开箱即用，无额外脚本。

**Non-Goals**
- 不修改任何 Java/前端业务代码。
- 不做 Nacos 配置内容安全加固（沿用超管凭据明文豁免）。
- 不管理生产环境（`*-prod.yaml`）。

## Decisions

### D1: 配置来源用 SQL 快照（而非运维脚本）

- **选择**：全部配置快照进 `docker/compose/init/sql/zz-nacos-config.sql`，由 MySQL 官方镜像 `docker-entrypoint-initdb.d` 首次初始化自动执行；已初始化环境手动 `docker exec -i sca-mysql mysql < sql` 重放。
- **理由**：符合用户"修复 docker-compose/配置而非加脚本"的偏好；SQL 与基础设施初始化一体化，无额外启动步骤。
- **替代**：bash 脚本（已废弃，用户不接受）；各服务本地 yml 内嵌（违背配置中心化）。

### D2: SQL 内容从 Nacos 实测值生成

- **选择**：用一次性工具（python，不保留在项目）从 Nacos API 拉取 11 个配置真实内容生成 SQL，含 `md5`（`MD5(content)`）。
- **理由**：保证 SQL 与 Nacos 当前运行值一致；`md5` 供 Nacos 变更检测。
- **替代**：手工编写 SQL（content 长、易错）；脚本维护双份（违背 D1）。

### D3: 幂等用 `ON DUPLICATE KEY UPDATE`

- **选择**：`INSERT ... ON DUPLICATE KEY UPDATE content/md5/type/gmt_modified`，重复执行覆盖更新。
- **理由**：Nacos `config_info` 有唯一键 `(data_id, group_id, tenant_id)`，天然适配；避免重复插入。

### D4: 命名空间创建一并纳入 SQL

- **选择**：SQL 开头 `INSERT INTO tenant_info` 创建 `sca-dev` 命名空间（`ON DUPLICATE KEY UPDATE`）。
- **理由**：首次部署时 Nacos 无 sca-dev 命名空间，服务配置无法落位；纳入 SQL 保证初始化完整。

### D5: 既有配置乱码修复

- **选择**：shared/auth 既有配置首行注释为 GBK/UTF-8 错乱，已用正确中文重写并写回 Nacos，再生成 SQL。
- **理由**：SQL 作为单一数据源，须从干净内容生成；乱码仅注释不影响功能，但影响可读性。

### D6: 敏感值保持 `${VAR:default}` 占位

- **选择**：SQL 中配置键值保留 `${MYSQL_PASSWORD:root}`、`${NACOS_PASSWORD:nacos}` 等占位，由服务启动时解析。
- **理由**：避免明文入库；默认值仅用于本地开发。

## Risks / Trade-offs

- [SQL 与 Nacos 运行值漂移]（手工改 Nacos 后未同步 SQL） → CLAUDE.md §11.4 明示"修改配置后同步更新 SQL 快照"。
- [首次初始化执行顺序] → 文件名 `zz-` 前缀确保排在 `nacos-mysql-schema.sql` 之后；SQL 内 `USE \`nacos\`` 保证库选择正确。
- [已初始化环境 SQL 不自动执行] → 文档给出手动重放命令；未来容器重建（删 volume）才自动导入。
- [Dubbo 认证配置遗漏] → SQL 模板已含 `registry`/`config-center`/`metadata-report` 三处 `username/password/namespace`，注释标明不可删。

## Migration Plan

1. 生成 `docker/compose/init/sql/zz-nacos-config.sql`（11 配置 + tenant_info）。
2. 手动执行 SQL 到当前 nacos 库（已初始化环境），验证 Nacos 配置正确。
3. 清理残留 Java 进程（gateway/auth），确保端口释放。
4. 命令行验证 system/article/comment 启动成功并注册 Nacos。
5. 回滚：删除 SQL 文件即可，不影响运行配置；如需还原可手动清空新增 dataId。

## Open Questions

无（SQL 方案、乱码修复、Dubbo 认证均已与用户确认或实测验证）。