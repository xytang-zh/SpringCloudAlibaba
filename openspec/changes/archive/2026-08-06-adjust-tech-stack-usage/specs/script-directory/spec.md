## MODIFIED Requirements

### Requirement: 统一脚本目录布局

项目根目录 SHALL 存在单一 `script/` 目录，作为所有基础设施编排、初始化与运维脚本的唯一存放位置；`docker/` 与 `scripts/` 两个目录 SHALL 不存在。`script/` SHALL 包含 `compose/`（compose 编排与凭据）与 `sql/`（SQL/JS 脚本）两个一级子目录，以及一份 `CLAUDE.md` 说明文件。

`sql/` 下 SHALL 分为 `init/`（容器首次启动自动执行）与 `manual/`（人工按需执行）两个子目录。`init/` SHALL 按目标中间件分子目录：`mysql/`（挂载 MySQL 容器）、`postgres/`（挂载 PostgreSQL 容器）、`mongodb/`（挂载 MongoDB 容器），各子目录内 SHALL 使用两位数字前缀固化执行顺序。

#### Scenario: 目录结构合规

- **WHEN** 检查项目根目录
- **THEN** 存在 `script/compose/`、`script/sql/init/`、`script/sql/manual/` 与 `script/CLAUDE.md`；不存在 `docker/` 与 `scripts/` 目录

#### Scenario: init 目录按中间件分子目录

- **WHEN** 检查 `script/sql/init/`
- **THEN** 存在 `mysql/`、`postgres/`、`mongodb/` 三个子目录，各子目录内脚本以两位数字前缀命名

#### Scenario: 说明文件呈现目录契约

- **WHEN** 阅读 `script/CLAUDE.md`
- **THEN** 其中包含 compose 文件清单、init/manual 两级脚本的用途说明、各中间件初始化目录与挂载关系、常用 docker compose 命令、基础设施端口表与运维规范

### Requirement: compose 编排文件位置与命名

基础设施编排 SHALL 以单文件 `script/compose/docker-compose.yml` 提供，无需按平台拆分；`script/compose/.env` SHALL 存放基础设施凭据（如 Nacos 认证密钥、PostgreSQL/Elasticsearch 密码），且 SHALL 保持 git ignored。

#### Scenario: 编排文件可启动

- **WHEN** 在仓库根执行 `docker compose -f script/compose/docker-compose.yml up -d`
- **THEN** MySQL/Redis/Nacos/PostgreSQL/Elasticsearch/MongoDB/XXL-JOB Admin 容器按定义启动，端口与仓库根 CLAUDE.md §5.3 端口表一致

#### Scenario: 凭据不落入版本库

- **WHEN** 检查 `.gitignore` 与 `git status`
- **THEN** `script/compose/.env` 不被跟踪，其中包含的中介件凭据不进入 git

### Requirement: 自动初始化脚本确定性排序

`script/sql/init/` 下各子目录中的脚本 SHALL 使用两位数字前缀（`01-`、`02-`、`03-`…）固化执行顺序，SHALL 被挂载到对应中间件容器的初始化目录（MySQL 挂载 `mysql/` 到 `docker-entrypoint-initdb.d`、PostgreSQL 挂载 `postgres/` 到 PG 容器初始化目录、MongoDB 挂载 `mongodb/` 到 MongoDB 容器初始化目录），容器首次启动时 SHALL 按各自子目录内的数字前缀升序依次执行，不依赖文件名除前缀外的其他排序约定。

#### Scenario: MySQL 初始化按前缀顺序执行

- **WHEN** MySQL 容器首次启动执行 `script/sql/init/mysql/` 下脚本
- **THEN** 依次执行 `01-nacos-db.sql`（建库建账号）→ `02-nacos-schema.sql`（建 Nacos 表）→ `03-nacos-config.sql`（写配置数据）→ `04-sca-system.sql`（建业务表）→ `05-xxl-job.sql`（建调度库），且 `03` 执行时 Nacos 表已存在

#### Scenario: PostgreSQL 初始化按前缀顺序执行

- **WHEN** PostgreSQL 容器首次启动执行 `script/sql/init/postgres/` 下脚本
- **THEN** 依次执行以两位数字前缀命名的评论建库建表脚本，评论库与表创建成功

#### Scenario: MongoDB 初始化按前缀顺序执行

- **WHEN** MongoDB 容器首次启动执行 `script/sql/init/mongodb/` 下脚本
- **THEN** 依次执行以两位数字前缀命名的 JS 初始化脚本，`sca_log` 库三集合创建成功

#### Scenario: init 子目录挂载到对应容器

- **WHEN** 检查 `script/compose/docker-compose.yml` 中各服务的 `volumes`
- **THEN** mysql 服务挂载 `../sql/init/mysql`、postgres 服务挂载 `../sql/init/postgres`、mongodb 服务挂载 `../sql/init/mongodb`，均以只读方式挂载到对应初始化目录

### Requirement: 初始化脚本目标数据库

与 Nacos 相关的自动初始化脚本 SHALL 显式作用于 `nacos` 库：`02-nacos-schema.sql` SHALL 以 `USE nacos;` 开头，`03-nacos-config.sql` SHALL 以 `USE nacos;` 开头；业务建表脚本 `04-sca-system.sql` SHALL 作用于默认库 `sca_system`；XXL-JOB 初始化脚本 SHALL 作用于 `xxl_job` 库；PostgreSQL 评论初始化脚本 SHALL 作用于评论库；MongoDB 初始化脚本 SHALL 作用于 `sca_log` 库。任一脚本 SHALL 不依赖数据库连接默认库来隐式确定目标库。

#### Scenario: Nacos 建表落在 nacos 库

- **WHEN** 检查 `script/sql/init/mysql/02-nacos-schema.sql` 与 `03-nacos-config.sql`
- **THEN** 两者均以 `USE nacos;` 开头，Nacos 表（`config_info`、`tenant_info` 等）与配置数据均写入 `nacos` 库而非 `sca_system`

#### Scenario: 业务表落在 sca_system 库

- **WHEN** 检查 `script/sql/init/mysql/04-sca-system.sql`
- **THEN** 其建表语句作用于 `sca_system` 库（默认库），不包含 `USE nacos` 或指向其他库的语句

#### Scenario: XXL-JOB 表落在 xxl_job 库

- **WHEN** 检查 `script/sql/init/mysql/05-xxl-job.sql`
- **THEN** 其建库建表语句作用于 `xxl_job` 库，包含 XXL-JOB 官方调度表

#### Scenario: 评论表落在 PG 评论库

- **WHEN** 检查 `script/sql/init/postgres/` 下评论初始化脚本
- **THEN** 其建库建表语句作用于独立评论库（`sca_comment`），不作用于其他库

#### Scenario: 日志集合落在 sca_log 库

- **WHEN** 检查 `script/sql/init/mongodb/` 下初始化脚本
- **THEN** 其集合创建作用于 `sca_log` 库，包含 `operation_log`、`behavior_trace`、`article_draft` 三个集合