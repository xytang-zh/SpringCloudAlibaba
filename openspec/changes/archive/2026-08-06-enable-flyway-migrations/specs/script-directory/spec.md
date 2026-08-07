## MODIFIED Requirements

### Requirement: 自动初始化脚本确定性排序

`script/sql/` 各数据库目录下的初始化脚本 SHALL 使用两位数字前缀（`01-`、`02-`…）固化执行顺序；无前缀脚本（`seed.sql`、`fix-mojibake.sql`）SHALL 视为手动执行，不参与容器自动初始化。MySQL 容器的 `docker-entrypoint-initdb.d` SHALL 逐文件挂载 `script/sql/mysql/` 下保留下来的基础设施脚本（官方镜像只遍历直接子文件、不递归子目录），按数字前缀升序依次执行；`postgres` 服务 SHALL 挂载 `script/sql/postgres/`，`mongodb` 服务 SHALL 挂载 `script/sql/mongodb/`。业务建表脚本（04/05）SHALL 不再存在，业务表由各服务通过 Flyway 在启动时创建。

#### Scenario: 初始化按前缀顺序执行

- **WHEN** MySQL 容器首次启动执行 initdb 脚本
- **THEN** 依次执行 `01-nacos-db.sh`（建库建账号）→ `02-nacos-schema.sql`（建 Nacos 表）→ `03-nacos-config.sql`（写配置数据）→ `06-xxl-job.sql`（建 XXL-JOB 调度库），且 `03` 执行时 Nacos 表已存在；`04-`、`05-` 业务建表脚本已删除不再执行

#### Scenario: 各数据库目录挂载到对应 entrypoint

- **WHEN** 检查 `script/docker/docker-compose.yml` 中各服务 `volumes`
- **THEN** mysql 服务存在指向 `../sql/mysql/*` 的逐文件挂载（含 `01-nacos-db.sh`、`02-nacos-schema.sql`、`03-nacos-config.sql`、`06-xxl-job.sql`，不含 `seed.sql`/`fix-mojibake.sql`，也不含已删除的 `04-`/`05-` 业务脚本），postgres 服务存在 `../sql/postgres` 挂载，mongodb 服务存在 `../sql/mongodb` 挂载，均以 `:ro` 挂载到各容器 `docker-entrypoint-initdb.d`

### Requirement: 初始化脚本目标数据库

与 Nacos 相关的自动初始化脚本 SHALL 显式作用于 `nacos` 库：`script/sql/mysql/02-nacos-schema.sql` SHALL 以 `USE nacos;` 开头，`script/sql/mysql/03-nacos-config.sql` SHALL 以 `USE nacos;` 开头。任一脚本 SHALL 不依赖数据库连接默认库来隐式确定目标库。`sca_system`、`sca_comment` 业务库 SHALL 由 compose 环境变量（`MYSQL_DATABASE`）或建库脚本创建，业务表 SHALL 由各服务 Flyway 迁移创建，业务建表脚本 SHALL 不再存在于本目录。

#### Scenario: Nacos 建表落在 nacos 库

- **WHEN** 检查 `script/sql/mysql/02-nacos-schema.sql` 与 `03-nacos-config.sql`
- **THEN** 两者均以 `USE nacos;` 开头，Nacos 表（`config_info`、`tenant_info` 等）与配置数据均写入 `nacos` 库而非 `sca_system`

#### Scenario: 业务表不再由容器脚本创建

- **WHEN** 检查 `script/sql/mysql/` 与 `script/sql/postgres/`
- **THEN** 不存在 `04-spring-cloud-system.sql`、`05-spring-cloud-article.sql` 业务建表脚本，`01-spring-cloud-comment.sql` 仅包含 `CREATE DATABASE sca_comment` 建库语句不再包含建表语句，业务表由各服务在启动时通过 Flyway 创建