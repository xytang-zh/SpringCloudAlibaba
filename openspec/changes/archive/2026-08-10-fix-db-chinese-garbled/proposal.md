# fix-db-chinese-garbled — 修复数据库中文乱码并根治 initdb 字符集

## Why

MySQL 业务库 `spring-cloud-system` / `spring-cloud-blog` 中 18 张表的表注释、175 列列注释，以及 4 张表的中文数据出现 **UTF-8 → Latin-1 双重编码乱码**（如「超级管理员」→ `è¶…çº§ç®¡ç†å‘˜`）。

根因：MySQL 8.4 容器内 `mysql` 客户端默认连接字符集为 **latin1**（容器无 `LANG` 环境，客户端回退 latin1），而 docker-entrypoint 执行 initdb SQL 脚本时不带 `--default-character-set` 参数。`02/03/06/07` 脚本均以 `SET NAMES utf8mb4;` 自愈，唯独 **`04-sca-system-tables.sql` 与 `05-sca-blog-tables.sql` 缺失**，导致其全部中文（DDL 注释 + INSERT 值）被双重编码。若不清除，`docker compose down -v` 重建后乱码必然复现。

## What Changes

- **根治（脚本修复）**：为 `04-sca-system-tables.sql`、`05-sca-blog-tables.sql` 补 `SET NAMES utf8mb4;`（与 02/03/06/07 对齐）；`01-nacos-db.sh` 的 `mysql` 调用加 `--default-character-set=utf8mb4`；PostgreSQL 脚本补 `SET client_encoding TO 'UTF8';` 兜底。
- **存量修复**：当前业务库全部为种子数据（system_user 5 / blog_article 12 / blog_column 4 / blog_message 0，无用户生成内容），推荐 `docker compose down -v` 清卷重建，重新执行修复后的 initdb 脚本一劳永逸；同时提供手动修复脚本（不丢数据路径）作为备选。
- **验证**：清卷重建后全库（MySQL/PG/Mongo/Nacos/XXL-JOB）扫描数据与注释，乱码正则 `[æåä]` 命中数必须为 0。

## Capabilities

### New Capabilities
- `db-charset-hygiene`: 数据库初始化与运行时中文完整性保障。要求所有 initdb 脚本显式声明 utf8mb4 连接字符集、重建后全库无乱码字符、容器内 mysql 客户端字符集可被脚本自愈。

### Modified Capabilities
（无既有 spec 变更）

## Impact

- **affected modules**
  - 后端：无 Java 代码变更（运行时 JDBC 已带 `characterEncoding=UTF-8`，见 Nacos `spring-cloud-*.yaml`）
  - 基础设施：`script/sql/mysql/04-sca-system-tables.sql`、`05-sca-blog-tables.sql`、`01-nacos-db.sh`、`script/sql/postgres/01-spring-cloud-blog.sql`、`script/docker/docker-compose.yml`（可选双保险）
  - 数据库：MySQL 两业务库（18 表注释 + 175 列注释 + 4 表数据）、PG 评论库（兜底）、Mongo（确认无需改）
- **风险**：清卷重建会清空当前卷数据（均为种子，重建后自动恢复）；手动修复路径不丢数据但需逐列 ALTER，工作量大。

## Non-goals

- 不修改后端应用代码与运行时 JDBC 配置（已正确）。
- 不迁移/重建既有用户生成数据（当前无用户生成内容）。
- 不处理 Nacos 配置内容乱码（`03` 已自愈，`config_info` 实测无乱码）。
- 不修改 `fix-mojibake.sql` 历史存档脚本（针对已废弃旧库旧表）。