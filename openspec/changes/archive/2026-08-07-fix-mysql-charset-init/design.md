## Context

实测结论（2026-08-07 诊断）：

- MySQL 服务端 `character_set_server=utf8mb4`、`collation_server=utf8mb4_unicode_ci`，t_article 表级字符集 utf8mb4，均正确。
- `03-nacos-config.sql` 已含 `SET NAMES utf8mb4;`，Nacos 配置中文当前正常（实测 `config_info` 内容无乱码）。
- **乱码集中在 seed.sql 导入的数据**：`t_article` 13 篇全部双重编码、`sys_role` 的"管理员"乱码；Flyway 写入的 `sys_dict` 等正常。seed.sql 无 `SET NAMES`，手动导入时连接字符集随客户端默认（latin1）导致 UTF-8 字节双重编码。
- Nacos 数据源 URL 为 `characterEncoding=utf8`，未按历史 `fix-chinese-garbled-text` D1 结论（`characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci`）统一。
- 历史 change 已修连接层（JDBC）、DDL 层（建表字符集）、存量数据（fix-mojibake.sql），但 **seed.sql 导入通道未做显式化**，成为漏网根因。

## Goals / Non-Goals

**Goals:**

- 从源头杜绝 SQL 导入乱码：全部 MySQL SQL 脚本显式 `SET NAMES utf8mb4;`，导入连接字符集不再依赖客户端默认。
- 后端读写链路显式 utf8mb4：Nacos 全部 `jdbc:mysql` URL 统一为 `characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci`。
- 端到端验收：清卷重建 → 自动导入 → 后端 Flyway 建表 → utf8mb4 导入 seed.sql → 数据库/Nacos/前端 5173 三层中文无乱码。

**Non-Goals:**

- 不改前端展示层（已确认 `<meta charset>` 与 HTTP 头正确，乱码源于数据）。
- 不改 Java 业务代码（无双重编码转换逻辑）。
- 不调整 compose 服务端字符集参数（已正确）与 initdb 挂载清单（seed.sql 保持手动，不纳入自动导入）。
- 不修复存量乱码数据——清卷重建后数据被清除，由修复后脚本重新导入。

## Decisions

### D1. 全部 MySQL SQL 脚本首行显式 `SET NAMES utf8mb4`

- `02-nacos-schema.sql`、`06-xxl-job.sql`：在 `USE` 语句前补 `SET NAMES utf8mb4;`。
- `seed.sql`、`fix-mojibake.sql`：在文件首行补 `SET NAMES utf8mb4;`。
- `03-nacos-config.sql`：已含，不动。
- 备选 A：依赖 docker-entrypoint.sh 连接继承 `character_set_server=utf8mb4` —— 对自动脚本可行，但手动脚本（seed.sql）在客户端默认 latin1 时仍会乱码，不满足"显式化"目标。
- 备选 B：compose 挂载中给 mysql 客户端加 `--default-character-set` —— 官方 entrypoint 走 socket 无此参数通道，不可行。
- 理由：`SET NAMES` 是 SQL 层跨客户端工具（CLI/Navicat/DBeaver）最通用、最强的显式声明，一处修改全链路生效。

### D2. Nacos JDBC URL 统一 utf8mb4 连接参数

将 `03-nacos-config.sql` 中全部 `jdbc:mysql://` URL 的 `characterEncoding=utf8` 替换为 `characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci`。

- 依据：历史 `fix-chinese-garbled-text` D1 实测结论——MySQL Connector/J 不接受 `characterEncoding=utf8mb4` 值（启动报 `Unsupported character encoding`）；`characterEncoding=UTF-8`（Java 标准名）+ `connectionCollation=utf8mb4_unicode_ci` 可确定 utf8mb4 连接。
- 备选：保持 `characterEncoding=utf8` —— 对 BMP 中文读写无实际问题，但语义含糊（Connector/J 将 utf8 映射 utf8mb3），与"显式化"目标冲突。

### D3. seed.sql 头部固化标准导入命令

在 `seed.sql` 头部注释补充：

```
mysql -uroot -proot --default-character-set=utf8mb4 sca_system < script/sql/mysql/seed.sql
```

并标注前置条件：先启动后端服务（gateway/auth/system/article）完成 Flyway 建表，再导入种子数据；强调非 utf8mb4 连接会导致双重编码乱码。

### D4. 端到端验收流程

1. **清卷重建**：`docker compose -f script/docker/docker-compose.yml down -v` 后 `up -d`，等待全部容器 healthy，自动导入 01-06。
2. **自动脚本验证**：直查 `nacos.config_info` 中文内容无乱码。
3. **启动后端**：启动 gateway/auth/system/article，Flyway 创建业务表。
4. **导入种子数据**：以 D3 标准命令执行 `seed.sql`。
5. **数据层验证**：直查 `t_article`/`sys_role` 中文无乱码，`SELECT` 无 `å`/`æ`/`ç` 特征。
6. **页面验证**：访问 `http://localhost:5173/`，文章标题/摘要/正文无乱码。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 清卷重建删除全部中间件数据卷（PG 评论、ES 索引、Mongo 日志、Redis 缓存） | 用户已确认接受全量清卷重建；重建后由初始化脚本重建基础设施数据 |
| 后端服务启动依赖 Nacos 配置与 ES 密码等环境变量 | 按 `script/CLAUDE.md` §5 注入 `ES_PASSWORD` 等变量后再启动；启动失败时按日志补齐 |
| seed.sql 若在 Flyway 建表前执行会失败 | 头部注释明确前置条件，验收流程按 D4 顺序执行 |
| `SET NAMES utf8mb4;` 对非 utf8mb4 表/列无效 | t_article 等业务表已由 Flyway 迁移声明 utf8mb4，验证清单含 `SHOW CREATE TABLE` 抽查 |