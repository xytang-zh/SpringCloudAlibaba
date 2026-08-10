## MODIFIED Requirements

### Requirement: 自动初始化脚本确定性排序

`script/sql/` 各数据库目录下的初始化脚本 SHALL 使用两位数字前缀（`01-`、`02-`…）固化执行顺序；无前缀脚本 SHALL 视为手动执行，不参与容器自动初始化。MySQL 容器 `docker-entrypoint-initdb.d` SHALL 挂载 `script/sql/mysql/` 下全部自动脚本（含业务建表脚本），`postgres` 服务 SHALL 挂载 `script/sql/postgres/`，`mongodb` 服务 SHALL 挂载 `script/sql/mongodb/`。业务建表脚本 SHALL 由 docker-initdb 统一执行，各服务不再通过 Flyway 建表。

#### Scenario: 初始化按前缀顺序执行

- **WHEN** MySQL 容器首次启动执行 initdb 脚本
- **THEN** 依次执行建库/建 Nacos 表/写配置/建 system 业务表/建 blog 业务表/建 XXL-JOB 表/写种子数据，业务表脚本在配置脚本之后执行

#### Scenario: 各数据库目录挂载到对应 entrypoint

- **WHEN** 检查 `script/docker/docker-compose.yml` 中各服务 `volumes`
- **THEN** mysql 服务挂载 `../sql/mysql/*`（含业务建表与种子脚本），postgres 服务挂载 `../sql/postgres`，mongodb 服务挂载 `../sql/mongodb`，均挂载到各容器 `docker-entrypoint-initdb.d`

### Requirement: 初始化脚本目标数据库

与 Nacos 相关的自动初始化脚本 SHALL 显式作用于 `nacos` 库：`02-nacos-schema.sql` SHALL 以 `USE nacos;` 开头，`03-nacos-config.sql` SHALL 以 `USE nacos;` 开头。业务库 SHALL 按以下方式创建与初始化：MySQL 容器首次启动 SHALL 自动创建 `spring-cloud-system` 与 `spring-cloud-blog` 两库并完成全部 system_*/blog_* 业务表与种子数据初始化；PostgreSQL 容器首次启动 SHALL 自动创建 `spring-cloud-blog` 库并完成评论表初始化。业务建表脚本 SHALL 存在于本目录（docker 管理），各服务不再持有迁移脚本。

#### Scenario: Nacos 建表落在 nacos 库

- **WHEN** 检查 `script/sql/mysql/02-nacos-schema.sql` 与 `03-nacos-config.sql`
- **THEN** 两者均以 `USE nacos;` 开头，Nacos 表与配置数据均写入 `nacos` 库

#### Scenario: 业务库由 docker 建表

- **WHEN** 检查 `script/sql/mysql/`、`script/sql/postgres/` 与各服务 `src/main/resources/db/migration`
- **THEN** mysql/postgres 目录存在 system_*/blog_*/blog_comment* 建表与种子脚本；各服务 `db/migration` 目录不存在（Flyway 已停用）