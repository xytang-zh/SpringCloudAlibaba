## 1. 后端 Flyway 依赖

- [x] 1.1 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/pom.xml` 的 `<dependencies>` 增加 `flyway-core` + `flyway-mysql`（不写 `<version>`，BOM 管理）
- [x] 1.2 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-article/pom.xml` 增加 `flyway-core` + `flyway-mysql`
- [x] 1.3 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-comment/pom.xml` 增加 `flyway-core` + `flyway-database-postgresql`
- [x] 1.4 编译验证：`cd spring-cloud-alibaba && mvn validate -q` 通过（checkstyle 不报错）；`mvn dependency:tree -pl spring-cloud-services/spring-cloud-system | grep flyway` 能查到 flyway 依赖

## 2. Nacos 配置（flyway 段）

- [x] 2.1 `script/sql/mysql/03-nacos-config.sql` 中 `spring-cloud-system.yaml` 的 `spring:` 下增加 `flyway.enabled: true` + `baseline-on-migrate: true`
- [x] 2.2 同上为 `spring-cloud-article.yaml` 增加（`enabled: true` + `baseline-on-migrate: true`）
- [x] 2.3 同上为 `spring-cloud-comment.yaml` 增加（**`enabled: false`** + `baseline-on-migrate: true`）
- [x] 2.4 重放配置快照：`docker exec -i sca-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql`，登录 Nacos 控制台（sca-dev 命名空间）确认三个 dataId 均含 `spring.flyway` 段

## 3. 修正迁移脚本

- [x] 3.1 `spring-cloud-system/.../db/migration/V1.0.0__init_system_tables.sql`：admin 密码 BCrypt → Argon2id（`$argon2id$v=19$m=16384,t=3,p=2$+27WTLFAqxSTRl5oyRAIjw$FDm+vGxZbK72A/m7fGobGmU6Kgg6RsyuHLHJnwyfXzc`），同步把 `sys_user.password` 列注释改为 "Argon2id 哈希存储，禁止明文"
- [x] 3.2 同一文件：删除第 8 节 `portal_content` 建表段（含索引），并同步更新脚本头部 `Platform MVP Foundation` 表清单注释
- [x] 3.3 `spring-cloud-article/.../db/migration/V1.0.0__init_article_tables.sql`：追加 `portal_content` 建表段（DDL 取自 `script/sql/mysql/05-spring-cloud-article.sql`，含 `slug` 唯一键与 3 个索引）
- [x] 3.4 `spring-cloud-comment/.../db/migration/V1.0.0__init_comment_tables.sql`：改写为 PG 方言（`DATETIME`→`TIMESTAMP`、列注释改 `COMMENT ON TABLE/COLUMN`、去 `utf8mb4`、`UNIQUE KEY`→`CONSTRAINT uk_... UNIQUE`），对齐 `script/sql/postgres/01-spring-cloud-comment.sql` 结构

## 4. script/sql 清理与 compose 同步

- [x] 4.1 删除 `script/sql/mysql/04-spring-cloud-system.sql` 与 `script/sql/mysql/05-spring-cloud-article.sql`
- [x] 4.2 `script/sql/postgres/01-spring-cloud-comment.sql` 精简为仅 `CREATE DATABASE sca_comment ENCODING 'UTF8';`（删除建表段与 COMMENT 语句）
- [x] 4.3 `script/docker/docker-compose.yml`：删除 mysql 服务对 `04-spring-cloud-system.sql`、`05-spring-cloud-article.sql` 的两行逐文件挂载
- [x] 4.4 验证：`docker compose -f script/docker/docker-compose.yml config -q && echo OK`（无挂载文件缺失或语法错误）

## 5. 端到端验证（清库重建）

- [x] 5.1 确认无重要数据后清卷重建：`docker compose -f script/docker/docker-compose.yml down -v && docker compose -f script/docker/docker-compose.yml up -d`
- [x] 5.2 启动 system：`cd spring-cloud-alibaba && mvn spring-boot:run -pl spring-cloud-services/spring-cloud-system -Dspring-boot.run.profiles=dev`，日志出现 Flyway 迁移成功，`docker exec -i sca-mysql mysql -uroot -proot -e "use sca_system; show tables;"` 包含 `sys_user/sys_role/sys_menu/flyway_schema_history` 等
- [x] 5.3 启动 article：确认其迁移脚本执行，`portal_content` 表存在于 `sca_system`
- [x] 5.4 启动 comment：确认日志无 Flyway 执行输出（`enabled: false` 生效）
- [x] 5.5 admin 登录验证：调用登录接口或 `mvn test`（Argon2id 校验 `admin123` 通过）

## 6. 文档与 spec 同步

- [x] 6.1 `script/CLAUDE.md`：更新 "业务表归属现状" 为 "已由各服务 Flyway 自动迁移管理"；删除文件树/脚本清单中的 `04-spring-cloud-system.sql`、`05-spring-cloud-article.sql`；`postgres/01` 说明改为 "建 sca_comment 库"；同步 §4.1 自动执行顺序表与 §6 规范
- [x] 6.2 同步 `openspec/specs/script-directory/spec.md` 主 spec（移除业务建表 Scenario，与本 change 的 delta 一致）；`spring-cloud-services/CLAUDE.md` 中 db/migration 相关说明如与实际不符则一并更新