## Purpose

定义 MySQL 中文数据全链路 UTF-8 编码规范：SQL 源文件编码、脚本连接字符集、JDBC 连接参数与种子数据导入命令四环节显式 utf8mb4，保证中文数据在写入、存储、读取链路不出现乱码，并可经容器重建、数据导入、页面展示三层独立验证。

## ADDED Requirements

### Requirement: SQL 脚本字符集显式声明

`script/sql/mysql/` 下全部 SQL 脚本（自动执行与手动执行）MUST 以 UTF-8 无 BOM 编码保存，且文件首行 MUST 显式声明 `SET NAMES utf8mb4;`，使导入连接字符集不依赖客户端默认值。服务端 `character_set_server`/`collation_server` MUST 为 `utf8mb4`/`utf8mb4_unicode_ci`（由 compose 参数保证）。

#### Scenario: 自动脚本首行声明 utf8mb4

- **WHEN** 检查 `script/sql/mysql/02-nacos-schema.sql`、`03-nacos-config.sql`、`06-xxl-job.sql`
- **THEN** 每个文件以 UTF-8 保存且首行（或首个语句前）存在 `SET NAMES utf8mb4;`

#### Scenario: 手动脚本首行声明 utf8mb4

- **WHEN** 检查 `script/sql/mysql/seed.sql`、`fix-mojibake.sql`
- **THEN** 每个文件以 UTF-8 保存且存在 `SET NAMES utf8mb4;`，导入时不受客户端 terminal locale 影响

#### Scenario: 服务端字符集为 utf8mb4

- **WHEN** 查询 MySQL `SHOW VARIABLES LIKE 'character_set_server'` 与 `collation_server`
- **THEN** 返回 `utf8mb4` 与 `utf8mb4_unicode_ci`

### Requirement: JDBC 连接参数 utf8mb4

Nacos 配置中全部 `jdbc:mysql` 数据源 URL（`spring-cloud-{svc}.yaml` 的 `spring.datasource.dynamic.datasource.master.url` 等）MUST 使用 utf8mb4 连接参数 `characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci`，禁止使用 `characterEncoding=utf8` 或省略字符集参数。后端读写链路经此连接访问 MySQL 时 MUST 以 utf8mb4 编解码。

#### Scenario: Nacos 配置 JDBC URL 合规

- **WHEN** 检查 `script/sql/mysql/03-nacos-config.sql` 中全部 `jdbc:mysql://` URL
- **THEN** 均包含 `characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci`，且不含 `characterEncoding=utf8`

#### Scenario: 后端写入中文可被正确读取

- **WHEN** 后端服务经 Nacos 配置的数据源连接 MySQL 写入一条中文文章
- **THEN** 数据库直查与接口返回均显示正确中文，无双重编码

### Requirement: 种子数据导入必须 utf8mb4 连接

`script/sql/mysql/seed.sql` MUST 在头部注释中写明标准执行命令 `mysql -uroot -proot --default-character-set=utf8mb4 sca_system < seed.sql` 及前置条件（先启动后端服务完成 Flyway 建表）。以该命令导入后，`t_article`、`sys_role` 等中文数据 MUST 无乱码；禁止使用不带 `--default-character-set=utf8mb4` 的连接导入含中文的种子数据。

#### Scenario: 标准命令导入无乱码

- **WHEN** 以 `mysql -uroot -proot --default-character-set=utf8mb4 sca_system < seed.sql` 导入种子数据
- **THEN** `t_article` 的 `title`/`summary`/`content_md` 与 `sys_role.role_name` 显示正确中文，无 `å`/`æ`/`ç` 等 latin1 特征字符

#### Scenario: 非 utf8mb4 连接导入被文档警示

- **WHEN** 阅读 `seed.sql` 头部注释
- **THEN** 明确标注"必须 utf8mb4 连接，否则双重编码乱码"，且给出标准命令示例

### Requirement: 重建后中文数据全链路无乱码

清卷重建（`docker compose down -v` 后 `up -d`）并完成自动导入后，Nacos 配置库（`nacos.config_info`）中的中文配置内容 MUST 无乱码；重建后以 utf8mb4 连接执行 `seed.sql` 导入种子数据，`http://localhost:5173/` 页面展示的文章标题与正文 MUST 无乱码。

#### Scenario: 自动导入脚本中文正常

- **WHEN** 清卷重建后查询 `nacos` 库 `config_info` 中 `spring-cloud-shared.yaml` 的 content
- **THEN** 中文注释与配置值显示正确，无双重编码特征字符

#### Scenario: 页面文章无乱码

- **WHEN** 访问 `http://localhost:5173/` 查看文章列表与详情
- **THEN** 文章标题、摘要、正文中文显示正确，与数据库直查结果一致