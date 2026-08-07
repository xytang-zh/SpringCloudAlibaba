## Why

MySQL 库表中中文字符全部乱码（UTF-8 → Latin-1 双重编码，如 `Spring Cloud Alibaba å®•…`）。实测定位根因：种子数据脚本 `script/sql/mysql/seed.sql` 缺少 `SET NAMES utf8mb4;`，手动导入时若客户端连接字符集非 utf8mb4（如 latin1），UTF-8 字节被按 latin1 解释后存入 utf8mb4 列，产生双重编码。受影响的 `t_article`（13 篇）与 `sys_role`（角色名）均为 seed.sql 写入的数据，而 Flyway 写入的 `sys_dict` 等正常，证明乱码只发生在导入通道。当前 `fix-mojibake.sql` 只能事后修复存量，未从源头杜绝重演。

## What Changes

- **SQL 脚本字符集显式化**：`script/sql/mysql/` 下全部 SQL 脚本（自动执行 `02-nacos-schema.sql`、`03-nacos-config.sql`、`06-xxl-job.sql`，手动执行 `seed.sql`、`fix-mojibake.sql`）首行显式声明 `SET NAMES utf8mb4;`，导入连接字符集不再依赖客户端默认（`03` 已含，其余补齐）。
- **种子数据导入命令固化**：`seed.sql` 头部注释补充标准执行命令 `mysql -uroot -proot --default-character-set=utf8mb4 sca_system < seed.sql` 与前置条件（先启动后端完成 Flyway 建表），避免导入通道再次踩坑。
- **JDBC 连接参数统一 utf8mb4**：Nacos 配置（`script/sql/mysql/03-nacos-config.sql` 全部 dataId 的 `jdbc:mysql` URL）统一为 `characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci`，替换当前 `characterEncoding=utf8`，与历史 `fix-chinese-garbled-text` 的 D1 结论对齐，后端读写链路显式 utf8mb4。
- **全链路重建验收**：`docker compose down -v` 清卷重建后自动导入脚本中文正常；重建后以 utf8mb4 连接执行 `seed.sql`，`t_article` 等中文数据无乱码；`http://localhost:5173/` 页面文章内容无乱码。

## Capabilities

### New Capabilities

- `data-encoding`: MySQL 全链路 UTF-8 编码规范——SQL 源文件为 UTF-8、每个 SQL 脚本首行显式 `SET NAMES utf8mb4;`、JDBC URL 使用 utf8mb4 连接参数、种子数据导入必须 utf8mb4 连接，保证中文数据在写入/存储/读取三条链路不出现乱码，并可经重建 + 导入 + 页面三层验证。

### Modified Capabilities

（无现有 spec 被修改。`script-directory` 的目录布局与执行顺序、`nacos-config` 的分层与凭据规则均不变，字符集要求由新建 `data-encoding` 能力域独立承载。）

## Impact

- **基础设施脚本**：
  - `script/sql/mysql/02-nacos-schema.sql`（补 `SET NAMES utf8mb4;`）
  - `script/sql/mysql/03-nacos-config.sql`（已有 `SET NAMES`，JDBC URL 统一 utf8mb4 参数）
  - `script/sql/mysql/06-xxl-job.sql`（补 `SET NAMES utf8mb4;`）
  - `script/sql/mysql/seed.sql`（补 `SET NAMES utf8mb4;` + 执行命令说明）
  - `script/sql/mysql/fix-mojibake.sql`（补 `SET NAMES utf8mb4;`，保持既有修复能力）
- **基础设施编排**：`script/docker/docker-compose.yml` 无需改动（MySQL 服务端字符集参数已正确，seed.sql 不挂载自动执行）。
- **数据**：清卷重建（`down -v`）删除全部中间件数据卷（PG 评论、ES 索引、Mongo 日志、Redis 缓存），由初始化脚本重建；文章数据由重建后 utf8mb4 连接执行 `seed.sql` 导入。
- **验证链路**：数据库直查 → Nacos 控制台 → `http://localhost:5173/` 文章页，三层确认中文无乱码。