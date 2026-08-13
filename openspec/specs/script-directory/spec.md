## Purpose

定义根级 `script/` 目录作为基础设施编排与辅助脚本的统一存放位置，规定 compose 编排、按数据库分组的初始化脚本与手动执行 SQL 的布局及执行契约，保证容器首次启动时数据库初始化按确定性顺序执行且作用于正确目标库。

## Requirements

### Requirement: 统一脚本目录布局

项目根目录 SHALL 存在单一 `script/` 目录，作为所有基础设施编排、初始化与运维脚本的唯一存放位置；`docker/` 与 `scripts/` 两个目录 SHALL 不存在。`script/` SHALL 包含：`docker/`（compose 编排与数据目录说明）、`elasticsearch/`（ES ik 镜像）、`sql/`（初始化脚本，按数据库分组：`mysql/`、`postgres/`、`mongodb/`），以及一份 `CLAUDE.md` 说明文件。

#### Scenario: 目录结构合规

- **WHEN** 检查项目根目录
- **THEN** 存在 `script/docker/`、`script/elasticsearch/`、`script/sql/mysql/`、`script/sql/postgres/`、`script/sql/mongodb/` 与 `script/CLAUDE.md`；不存在 `docker/` 与 `scripts/` 目录

#### Scenario: 说明文件呈现目录契约

- **WHEN** 阅读 `script/CLAUDE.md`
- **THEN** 其中包含 compose 文件清单、各数据库目录初始化脚本的用途说明、常用 docker compose 命令、基础设施端口表与运维规范

### Requirement: compose 编排文件位置与命名

基础设施编排 SHALL 以单文件 `script/docker/docker-compose.yml` 提供，无需按平台拆分；基础设施凭据（如 Nacos 认证密钥）SHALL 直接内联于 `docker-compose.yml`（学习项目取舍），`script/docker/` 下 MUST NOT 存在 `.env*` 凭据文件。有状态容器数据 SHALL 以 bind mount 持久化到 `script/docker/data/{服务名}/`，该目录被 `.gitignore` 忽略。

#### Scenario: 编排文件可启动

- **WHEN** 在仓库根执行 `docker compose -f script/docker/docker-compose.yml up -d`
- **THEN** MySQL/Redis/Nacos 容器按定义启动，端口与仓库根 CLAUDE.md §5.3 端口表一致

#### Scenario: 凭据内联开箱即用

- **WHEN** 在仓库根执行 `docker compose -f script/docker/docker-compose.yml up -d`
- **THEN** 无 `.env` 前置要求、凭据由 compose 内联值提供，容器正常启动；`script/docker/data/` 不被 git 跟踪（运行时数据不进入 git）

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

### Requirement: 手动执行脚本归类

人工按需执行的 SQL 脚本 SHALL 存放于 `script/sql/mysql/`，无数字前缀，包括乱码修复脚本 `fix-mojibake.sql`，且 SHALL 在脚本头部注释中写明执行前置条件与命令；其 SHALL 不被 compose 挂载进任何容器自动执行。种子数据已并入自动初始化脚本（`07-sca-seed.sql`），不再作为手动脚本。

#### Scenario: 手动脚本位置与说明

- **WHEN** 查看 `script/sql/mysql/`
- **THEN** 存在 `fix-mojibake.sql`（乱码修复，头部注释含执行命令与前提条件），且 compose 中 mysql 服务 volumes 不包含该文件；自动脚本含 `07-sca-seed.sql` 种子数据