## 1. SQL 脚本字符集显式化

- [x] 1.1 `script/sql/mysql/02-nacos-schema.sql`：在 `USE nacos;` 前补 `SET NAMES utf8mb4;`
- [x] 1.2 `script/sql/mysql/06-xxl-job.sql`：在文件开头补 `SET NAMES utf8mb4;`
- [x] 1.3 `script/sql/mysql/seed.sql`：文件首行补 `SET NAMES utf8mb4;`，并在头部注释补充标准导入命令 `mysql -uroot -proot --default-character-set=utf8mb4 sca_system < seed.sql` 与前置条件（先启动后端完成 Flyway 建表，非 utf8mb4 连接会双重编码乱码）
- [x] 1.4 `script/sql/mysql/fix-mojibake.sql`：文件首行补 `SET NAMES utf8mb4;`

## 2. Nacos JDBC 连接参数统一

- [x] 2.1 `script/sql/mysql/03-nacos-config.sql`：将全部 `jdbc:mysql://` URL 的 `characterEncoding=utf8` 替换为 `characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci`（保留 `useUnicode=true` 等其余参数）

## 3. 清卷重建与自动导入验证

- [x] 3.1 执行 `docker compose -f script/docker/docker-compose.yml down -v` 清卷，再 `up -d` 重建，等待全部容器 healthy（mysql/nacos/postgres/es/mongo/redis/xxl-job）
- [x] 3.2 直查 `nacos.config_info` 中 `spring-cloud-shared.yaml` 等中文配置内容，确认无乱码（自动导入链路验证）
- [x] 3.3 启动后端服务（gateway/auth/system/article），确认 Flyway 完成业务表建表且服务注册 Nacos

## 4. 种子数据导入与端到端验收

- [x] 4.1 以 utf8mb4 连接执行 `mysql -uroot -proot --default-character-set=utf8mb4 sca_system < script/sql/mysql/seed.sql`
- [x] 4.2 直查 `t_article`（title/summary/content_md）与 `sys_role.role_name`，确认无 `å`/`æ`/`ç` 特征字符、中文正常
- [x] 4.3 访问 `http://localhost:5173/`，确认文章列表与详情标题/摘要/正文无乱码
- [x] 4.4 更新 `script/CLAUDE.md` §4.2 手动执行脚本说明，将 `seed.sql` 执行命令补为带 `--default-character-set=utf8mb4` 的标准命令