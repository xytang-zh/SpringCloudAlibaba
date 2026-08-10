## 1. 脚本修复（根治 initdb 乱码）

- [x] 1.1 `script/sql/mysql/04-sca-system-tables.sql`：在 `USE \`spring-cloud-system\`;` 之前补 `SET NAMES utf8mb4;`（对齐 02/03/06/07）
- [x] 1.2 `script/sql/mysql/05-sca-blog-tables.sql`：文件头部补 `SET NAMES utf8mb4;`
- [x] 1.3 `script/sql/mysql/01-nacos-db.sh`：`mysql` 调用追加 `--default-character-set=utf8mb4`
- [x] 1.4 `script/sql/postgres/01-spring-cloud-blog.sql`：头部补 `SET client_encoding TO 'UTF8';`（兜底）
- [x] 1.5 `script/CLAUDE.md`：同步说明「含中文的 initdb 脚本必须声明 utf8mb4 连接字符集」

## 2. 存量修复（清卷重建）

- [x] 2.1 重建前确认无用户生成内容：`docker exec -i blog-mysql mysql -uroot -proot --default-character-set=utf8mb4 -e "SELECT COUNT(*) FROM \`spring-cloud-system\`.system_user; SELECT COUNT(*) FROM \`spring-cloud-blog\`.blog_article;"`
- [x] 2.2 **注意**：`down -v` 对 bind mount（`script/data/`）无效，须 `down` 后手动删除 `script/data/*` 数据目录再 `up -d`（已执行）
- [x] 2.3 等待全部容器 healthy（mysql/nacos/postgres/es/mongo/xxl-job/redis/minio）

## 3. 验证（重建后全库无乱码）

- [x] 3.1 MySQL 数据扫描为 0：system/blog 两库全部中文数据字段匹配 `REGEXP '[æåä]'` 计数 = 0
- [x] 3.2 MySQL 注释扫描为 0：`TABLE_COMMENT`/`COLUMN_COMMENT` 匹配 `REGEXP '[æåä]'` 计数 = 0
- [x] 3.3 其他数据源扫描为 0：PG 评论库中文、Mongo 四集合、Nacos `config_info` 内容均无 `[æåä]`
- [x] 3.4 种子数据完整性抽查：`system_user` 5 账号、`system_role` 三角色、`system_menu` 菜单、`blog_article` 12 篇、`blog_column` 4 专栏中文可读
- [x] 3.5 清卷重建二次演练确认：重复清卷重建（down + 删 `script/data/*` + up -d）后仍无乱码（根治性验收）