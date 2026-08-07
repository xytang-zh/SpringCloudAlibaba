## Purpose

定义根级 `script/` 目录作为基础设施编排与辅助脚本的统一存放位置，规定 compose 编排、自动初始化 SQL 与手动执行 SQL 的布局及执行契约，保证容器首次启动时数据库初始化按确定性顺序执行且作用于正确目标库。

## ADDED Requirements

### Requirement: 统一脚本目录布局

项目根目录 SHALL 存在单一 `script/` 目录，作为所有基础设施编排、初始化与运维脚本的唯一存放位置；`docker/` 与 `scripts/` 两个目录 SHALL 不存在。`script/` SHALL 包含 `compose/`（compose 编排与凭据）与 `sql/`（SQL 脚本）两个一级子目录，以及一份 `CLAUDE.md` 说明文件。

`sql/` 下 SHALL 分为 `init/`（容器首次启动自动执行）与 `manual/`（人工按需执行）两个子目录。

#### Scenario: 目录结构合规

- **WHEN** 检查项目根目录
- **THEN** 存在 `script/compose/`、`script/sql/init/`、`script/sql/manual/` 与 `script/CLAUDE.md`；不存在 `docker/` 与 `scripts/` 目录

#### Scenario: 说明文件呈现目录契约

- **WHEN** 阅读 `script/CLAUDE.md`
- **THEN** 其中包含 compose 文件清单、init/manual 两级 SQL 的用途说明、常用 docker compose 命令、基础设施端口表与运维规范

### Requirement: compose 编排文件位置与命名

基础设施编排 SHALL 以单文件 `script/compose/docker-compose.yml` 提供，无需按平台拆分；`script/compose/.env` SHALL 存放基础设施凭据（如 Nacos 认证密钥），且 SHALL 保持 git ignored。

#### Scenario: 编排文件可启动

- **WHEN** 在仓库根执行 `docker compose -f script/compose/docker-compose.yml up -d`
- **THEN** MySQL/Redis/Nacos 容器按定义启动，端口与仓库根 CLAUDE.md §5.3 端口表一致

#### Scenario: 凭据不落入版本库

- **WHEN** 检查 `.gitignore` 与 `git status`
- **THEN** `script/compose/.env` 不被跟踪，其中包含的 Nacos 认证密钥不进入 git

### Requirement: 自动初始化脚本确定性排序

`script/sql/init/` 下的 SQL SHALL 使用两位数字前缀（`01-`、`02-`、`03-`、`04-`）固化执行顺序，SHALL 被挂载到 MySQL 容器的 `docker-entrypoint-initdb.d`，容器首次启动时 SHALL 按数字前缀升序依次执行，不依赖文件名除前缀外的其他排序约定。

#### Scenario: 初始化按前缀顺序执行

- **WHEN** 容器首次启动执行 `script/sql/init/` 下脚本
- **THEN** 依次执行 `01-nacos-db.sql`（建库建账号）→ `02-nacos-schema.sql`（建 Nacos 表）→ `03-nacos-config.sql`（写配置数据）→ `04-sca-system.sql`（建业务表），且 `03` 执行时 Nacos 表已存在

#### Scenario: init 目录挂载到 entrypoint

- **WHEN** 检查 `script/compose/docker-compose.yml` 中 mysql 服务的 `volumes`
- **THEN** 存在 `../sql/init:/docker-entrypoint-initdb.d:ro` 形式的挂载，指向 `script/sql/init/`

### Requirement: 初始化脚本目标数据库

与 Nacos 相关的自动初始化脚本 SHALL 显式作用于 `nacos` 库：`02-nacos-schema.sql` SHALL 以 `USE nacos;` 开头，`03-nacos-config.sql` SHALL 以 `USE nacos;` 开头；业务建表脚本 `04-sca-system.sql` SHALL 作用于默认库 `sca_system`。任一脚本 SHALL 不依赖数据库连接默认库来隐式确定目标库。

#### Scenario: Nacos 建表落在 nacos 库

- **WHEN** 检查 `script/sql/init/02-nacos-schema.sql` 与 `03-nacos-config.sql`
- **THEN** 两者均以 `USE nacos;` 开头，Nacos 表（`config_info`、`tenant_info` 等）与配置数据均写入 `nacos` 库而非 `sca_system`

#### Scenario: 业务表落在 sca_system 库

- **WHEN** 检查 `script/sql/init/04-sca-system.sql`
- **THEN** 其建表语句作用于 `sca_system` 库（默认库），不包含 `USE nacos` 或指向其他库的语句

### Requirement: 手动执行脚本归类

人工按需执行的 SQL 脚本 SHALL 存放于 `script/sql/manual/`，包括种子数据脚本 `seed.sql` 与乱码修复脚本 `fix-mojibake.sql`，且 SHALL 在脚本头部注释中写明执行前置条件与命令。

#### Scenario: 手动脚本位置与说明

- **WHEN** 查看 `script/sql/manual/`
- **THEN** 存在 `seed.sql`（种子数据，含 `Admin@123` 账号说明）与 `fix-mojibake.sql`（乱码修复），两者头部注释含执行命令与前提条件