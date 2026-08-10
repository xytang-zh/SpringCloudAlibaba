## Context

乱码根因与范围已在 proposal.md「Why」确认：MySQL 8.4 容器内 `mysql` 客户端默认连接字符集为 **latin1**（容器无 `LANG` 环境），docker-entrypoint 的 `docker_process_sql` 执行 `.sql` 时不带 `--default-character-set` 参数。`02/03/06/07` 脚本已用 `SET NAMES utf8mb4;` 自愈，唯 `04`、`05` 缺失，导致 system/blog 两库 18 表注释 + 175 列注释 + 4 表中文数据双重编码。

约束：初始化脚本由 `script/docker/docker-compose.yml` 逐文件挂载到 MySQL 容器 `docker-entrypoint-initdb.d`，首次启动自动执行；业务库当前全部为种子数据（详见 proposal「What Changes」）。

相关流程：

```
docker compose up -d
    └─ mysql 容器首次启动
        └─ docker-process-init-files 遍历 initdb.d/*.sql
            └─ docker_process_sql < xxx.sql   ← mysql 客户端，默认连接字符集=latin1
                ├─ 02/03/06/07：脚本内 SET NAMES utf8mb4 → 中文正确 ✅
                └─ 04/05：无 SET NAMES → UTF-8 字节按 latin1 读 → 双重编码乱码 ❌
```

## Goals / Non-Goals

**Goals:**
- 根治 initdb 阶段中文乱码：`04`/`05` 与其余脚本一致自愈，清卷重建后全库无乱码。
- 为 PostgreSQL 与 Mongo 初始化脚本补字符集兜底，形成统一约束。
- 提供当前存量乱码的修复路径，并验证清卷重建后乱码 = 0。

**Non-Goals:**
- 不修改后端 Java 代码与运行时 JDBC URL（已带 `characterEncoding=UTF-8`，实测安全）。
- 不重写 `fix-mojibake.sql` 历史存档（针对旧库旧表）。
- 不改动 docker-entrypoint 镜像本身（不引入自定义镜像）。

## Decisions

### D1：修复方式 = 脚本内 `SET NAMES utf8mb4;`（而非镜像环境变量）
- **选择**：为 `04-sca-system-tables.sql`、`05-sca-blog-tables.sql` 文件开头补 `SET NAMES utf8mb4;`，与 `02/03/06/07` 完全一致；`01-nacos-db.sh` 的 `mysql` 调用追加 `--default-character-set=utf8mb4`。
- **理由**：实测 `mysql:8.4.3` 镜像 `docker-entrypoint.sh` 的 `docker_process_sql` 硬编码 `mysql --comments ...`，**不支持** `MYSQL_INITDB_CHARSET` 环境变量（MySQL 官方镜像直到 8.0.28 才引入该变量，8.4.3 脚本中未找到），故无法通过 compose 环境变量统一注入。脚本内 `SET NAMES` 是镜像不可变前提下的唯一可靠手段，且与既有 6 个脚本的模式对齐。
- **备选**：自定义 MySQL 镜像改写 `docker_process_sql` → 维护成本高、破坏官方镜像升级路径，否决。

### D2：存量修复 = 推荐清卷重建（`down -v` + `up -d`）
- **选择**：直接 `docker compose down -v && docker compose up -d`，配合修复后的 initdb 脚本重灌。
- **理由**：① 当前业务库全部为种子数据（system_user 5 / blog_article 12 / blog_column 4 / blog_message 0，无用户生成内容），重建无损失；② 乱码覆盖 18 表注释 + 175 列注释，手动 `ALTER TABLE ... MODIFY COLUMN` 逐列修复工作量大且易漏，重建一劳永逸；③ 用户明确要求「清除重启 docker compose 后不再乱码」，重建路径即为验收路径。
- **备选**：编写手动修复脚本（`UPDATE` 数据 + `ALTER` 注释）不丢数据 → 仅在其他库存在用户生成内容时启用，本 change 不实现，记录为 Open Question 之外的运维指引。

### D3：PG/Mongo 兜底
- **选择**：PostgreSQL 初始化脚本 `01-spring-cloud-blog.sql` 头部补 `SET client_encoding TO 'UTF8';`（PG 官方镜像默认 client_encoding 跟随数据库 UTF8，属于防御性兜底）；MongoDB `.js` 脚本内部即 UTF-8，无需改动。
- **理由**：实测 PG 评论库中文正常、Mongo 四集合中文正常，兜底仅为防止未来环境差异（如 `LANG=C`）引入回归。

## Risks / Trade-offs

- [清卷重建会清空当前 MySQL/PG/Mongo 卷数据] → 当前均为种子数据，重建后由 initdb 自动恢复；执行前再次 `SELECT` 确认无用户生成内容。
- [`SET NAMES utf8mb4` 对 `02-nacos-schema.sql` 的 utf8mb3 表不兼容] → 实测 nacos 官方脚本含该语句且 `config_info` 正常，SET NAMES 仅影响会话连接字符集，不影响建表声明字符集，无风险。
- [手动运维重放脚本时忘记 utf8mb4] → 靠脚本内 `SET NAMES` 自愈，不依赖运维命令带参；`script/sql/CLAUDE.md` 同步更新说明。

## Migration Plan

1. 修改 `04`/`05` 脚本头部补 `SET NAMES utf8mb4;`；`01-nacos-db.sh` 补 `--default-character-set=utf8mb4`；PG 脚本补 `SET client_encoding TO 'UTF8';`。
2. 备份当前卷（可选，`docker compose stop` 后仅读）。
3. `docker compose down -v` 清除卷 → `docker compose up -d` 重建，initdb 自动执行修复后脚本。
4. 全库扫描验证（数据 + 表注释 + 列注释，正则 `[æåä]` 命中 = 0），比对种子数据完整性。
5. 回滚：若重建失败，恢复卷备份或重新执行原始脚本（乱码仅存在于注释与种子，不影响功能）。