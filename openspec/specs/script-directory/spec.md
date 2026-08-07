## Purpose

定义根级 `script/` 目录作为基础设施编排与辅助脚本的统一存放位置，规定 compose 编排、按数据库分组的初始化脚本与手动执行 SQL 的布局及执行契约，保证容器首次启动时数据库初始化按确定性顺序执行且作用于正确目标库。

## Requirements

### Requirement: 统一脚本目录布局

项目根目录 SHALL 存在单一 `script/` 目录，作为所有基础设施编排、初始化与运维脚本的唯一存放位置；`docker/` 与 `scripts/` 两个目录 SHALL 不存在。`script/` SHALL 包含：`docker/`（compose 编排、凭据与数据卷说明）、`elasticsearch/`（ES ik 镜像）、`sql/`（初始化脚本，按数据库分组：`mysql/`、`postgres/`、`mongodb/`），以及一份 `CLAUDE.md` 说明文件。

#### Scenario: 目录结构合规

- **WHEN** 检查项目根目录
- **THEN** 存在 `script/docker/`、`script/elasticsearch/`、`script/sql/mysql/`、`script/sql/postgres/`、`script/sql/mongodb/` 与 `script/CLAUDE.md`；不存在 `docker/` 与 `scripts/` 目录

#### Scenario: 说明文件呈现目录契约

- **WHEN** 阅读 `script/CLAUDE.md`
- **THEN** 其中包含 compose 文件清单、各数据库目录初始化脚本的用途说明、常用 docker compose 命令、基础设施端口表与运维规范

### Requirement: compose 编排文件位置与命名

基础设施编排 SHALL 以单文件 `script/docker/docker-compose.yml` 提供，无需按平台拆分；`script/docker/.env` SHALL 存放基础设施凭据（如 Nacos 认证密钥），且 SHALL 保持 git ignored。中间件数据持久化 SHALL 使用 Docker 命名卷（named volumes），`script/docker/data/` SHALL 仅作说明文档，不实际挂载数据。

#### Scenario: 编排文件可启动

- **WHEN** 在仓库根执行 `docker compose -f script/docker/docker-compose.yml up -d`
- **THEN** MySQL/Redis/Nacos 容器按定义启动，端口与仓库根 CLAUDE.md §5.3 端口表一致

#### Scenario: 凭据不落入版本库

- **WHEN** 检查 `.gitignore` 与 `git status`
- **THEN** `script/docker/.env` 不被跟踪，其中包含的 Nacos 认证密钥不进入 git

### Requirement: 自动初始化脚本确定性排序

`script/sql/` 各数据库目录下的初始化脚本 SHALL 使用两位数字前缀（`01-`、`02-`…）固化执行顺序；无前缀脚本（`seed.sql`、`fix-mojibake.sql`）SHALL 视为手动执行，不参与容器自动初始化。MySQL 容器的 `docker-entrypoint-initdb.d` SHALL 逐文件挂载 `script/sql/mysql/` 下保留下来的基础设施脚本（官方镜像只遍历直接子文件、不递归子目录），按数字前缀升序依次执行；`postgres` 服务 SHALL 挂载 `script/sql/postgres/`，`mongodb` 服务 SHALL 挂载 `script/sql/mongodb/`。业务建表脚本（`04-`/`05-`）SHALL 不再存在，业务表由各服务通过 Flyway 在启动时创建。

#### Scenario: 初始化按前缀顺序执行

- **WHEN** MySQL 容器首次启动执行 initdb 脚本
- **THEN** 依次执行 `01-nacos-db.sh`（建库建账号）→ `02-nacos-schema.sql`（建 Nacos 表）→ `03-nacos-config.sql`（写配置数据）→ `06-xxl-job.sql`（建 XXL-JOB 调度库），且 `03` 执行时 Nacos 表已存在；`04-`、`05-` 业务建表脚本已删除不再执行

#### Scenario: 各数据库目录挂载到对应 entrypoint

- **WHEN** 检查 `script/docker/docker-compose.yml` 中各服务 `volumes`
- **THEN** mysql 服务存在指向 `../sql/mysql/*` 的逐文件挂载（不含 `seed.sql`/`fix-mojibake.sql`），postgres 服务存在 `../sql/postgres` 挂载，mongodb 服务存在 `../sql/mongodb` 挂载，均以 `:ro` 挂载到各容器 `docker-entrypoint-initdb.d`

### Requirement: 初始化脚本目标数据库

与 Nacos 相关的自动初始化脚本 SHALL 显式作用于 `nacos` 库：`script/sql/mysql/02-nacos-schema.sql` SHALL 以 `USE nacos;` 开头，`script/sql/mysql/03-nacos-config.sql` SHALL 以 `USE nacos;` 开头。任一脚本 SHALL 不依赖数据库连接默认库来隐式确定目标库。`sca_system`、`sca_comment` 业务库 SHALL 由 compose 环境变量（`MYSQL_DATABASE`）或建库脚本创建，业务表 SHALL 由各服务 Flyway 迁移创建，业务建表脚本 SHALL 不再存在于本目录。

#### Scenario: Nacos 建表落在 nacos 库

- **WHEN** 检查 `script/sql/mysql/02-nacos-schema.sql` 与 `03-nacos-config.sql`
- **THEN** 两者均以 `USE nacos;` 开头，Nacos 表（`config_info`、`tenant_info` 等）与配置数据均写入 `nacos` 库而非 `sca_system`

#### Scenario: 业务表不再由容器脚本创建

- **WHEN** 检查 `script/sql/mysql/` 与 `script/sql/postgres/`
- **THEN** 不存在 `04-spring-cloud-system.sql`、`05-spring-cloud-article.sql` 业务建表脚本，`01-spring-cloud-comment.sql` 仅包含 `CREATE DATABASE sca_comment` 建库语句不再包含建表语句，业务表由各服务在启动时通过 Flyway 创建

### Requirement: 手动执行脚本归类

人工按需执行的 SQL 脚本 SHALL 存放于 `script/sql/mysql/`，无数字前缀，包括种子数据脚本 `seed.sql` 与乱码修复脚本 `fix-mojibake.sql`，且 SHALL 在脚本头部注释中写明执行前置条件与命令；二者 SHALL 不被 compose 挂载进任何容器自动执行。

#### Scenario: 手动脚本位置与说明

- **WHEN** 查看 `script/sql/mysql/`
- **THEN** 存在 `seed.sql`（种子数据，含 `Admin@123` 账号说明）与 `fix-mojibake.sql`（乱码修复），两者头部注释含执行命令与前提条件，且 compose 中 mysql 服务 volumes 不包含这两个文件