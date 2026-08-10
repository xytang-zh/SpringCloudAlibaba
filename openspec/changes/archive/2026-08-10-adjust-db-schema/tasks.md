## 1. 基础设施脚本与建库

- [x] 1.1 修改 `script/sql/mysql/01-nacos-db.sh`：在创建 nacos 库的同时 `CREATE DATABASE IF NOT EXISTS spring-cloud-system` 与 `spring-cloud-blog`。验收：脚本执行后 MySQL 存在 3 个库
- [x] 1.2 修改 `script/sql/postgres/01-spring-cloud-comment.sql`：`CREATE DATABASE sca_comment` 改为 `CREATE DATABASE spring-cloud-comment`。验收：PG 容器首次启动后存在 spring-cloud-comment 库
- [x] 1.3 修改 `script/sql/mysql/03-nacos-config.sql`：auth/system 的 master URL、blog 的 master URL 与 comment URL 指向新库名。验收：`grep -n "spring-cloud-system\|spring-cloud-blog\|spring-cloud-comment" 03-nacos-config.sql` 命中 4 处数据源
- [x] 1.4 重写 `script/sql/mysql/seed.sql`：system_user 直写 role_id、system_role 三角色、system_role_menu 等级迁移、全部表名换新。验收：seed 执行后 admin 登录角色为 admin

## 2. system 服务迁移脚本与代码

- [x] 2.1 重写 `spring-cloud-services/spring-cloud-system/src/main/resources/db/migration/V1.0.0__init_system_tables.sql`：新表 system_user/system_role/system_menu/system_role_menu，system_user 含 role_id 无 dept_id、system_role 含 permission_level 无 data_scope，全部枚举字段补注释，内置三角色+菜单种子数据。验收：启动 system 服务后 4 张表结构与注释符合 db-schema-convention spec
- [x] 2.2 重写 system 迁移脚本 `V1.1.0__monitor_and_operation_log_tables.sql`：system_monitor_metric/system_monitor_alert_rule/system_monitor_alert/system_operation_log_202608。验收：4 表存在且前缀 system_
- [x] 2.3 更新 system 实体类：`User` 删 deptId 加 roleId、`Role` 删 dataScope 加 permissionLevel、`Menu`/`Follow`/`Message`/monitor 实体 `@TableName` 改新表名。验收：`mvn compile -pl spring-cloud-services/spring-cloud-system -am -DskipTests` 通过
- [x] 2.4 更新 system Mapper SQL 与 Monitor/OperationLog 表名（`monitor_metric`→`system_monitor_metric`、`biz_operation_log`→`system_operation_log` 等）。验收：`grep -rn "monitor_metric\|biz_operation_log\|sys_user\|sys_role\b" spring-cloud-services/spring-cloud-system/src` 无旧表名
- [x] 2.5 改造 `UserServiceImpl` 分配角色逻辑：多对多 sys_user_role 改为更新 system_user.role_id。验收：分配角色接口更新后用户 role_id 变化
- [x] 2.6 改造菜单查询：`MenuMapper.selectByUserId`/`selectPermsByUserId` 按「用户角色等级 ≤ 绑定角色等级」的 role_menu 并集过滤。验收：admin 登录可见 user+admin 菜单，super_admin 全量
- [x] 2.7 更新 `UserRpcService` 角色/权限码查询（`RoleMapper` 等级继承返回角色码）。验收：auth 侧 StpInterface 返回 user/admin/super_admin 角色码
- [x] 2.8 更新角色码常量（USER/AUTHOR/ADMIN → user/admin/super_admin）与 `@SaCheckRole("admin")` 注解。验收：`grep -rn "ADMIN\|AUTHOR" spring-cloud-services/spring-cloud-system/src/main/java` 仅剩业务无关命中

## 3. blog 服务迁移脚本与代码

- [x] 3.1 重写 `spring-cloud-services/spring-cloud-blog/src/main/resources/db/migration/mysql/V1.0.0__init_blog_tables.sql`：blog_article/blog_like/blog_favorite/blog_column/blog_column_subscribe/blog_follow/blog_message/blog_chat_conversation/blog_chat_message/blog_es_sync_task，枚举字段补注释。验收：blog 服务 MySQL Flyway 执行后 10 表存在
- [x] 3.2 重写 `spring-cloud-services/spring-cloud-blog/src/main/resources/db/migration/postgres/V1.0.0__init_comment_tables.sql`：blog_comment/blog_comment_like/blog_es_sync_task。验收：PG 中 3 表存在且 blog_comment_like 有 (comment_id,user_id) 唯一约束
- [x] 3.3 更新 blog 实体类 `@TableName` 与 Mapper XML 表名（Article/LikeRecord/Favorite/Column/ColumnSubscribe/Follow/Message/ChatConversation/ChatMessage/EsSyncTask/Comment/CommentLike）。验收：`mvn compile -pl spring-cloud-services/spring-cloud-blog -am -DskipTests` 通过
- [x] 3.4 t_follow/t_message 归属迁移：确认 Java 代码归属（若仍由 system 服务提供接口，则 system 服务保持读写但数据源仍连 spring-cloud-system 库——需与 3.5 决策对齐）。验收：follow/message 接口功能正常
- [x] 3.5 对齐 blog 服务数据源：master 指向 spring-cloud-blog、comment 指向 spring-cloud-comment，确认 t_follow/t_message 表所在库与代码数据源一致。验收：blog 服务启动日志无建表/连接错误

## 4. auth 服务

- [x] 4.1 改造 `AuthServiceImpl` 登录角色查询：由 `sys_user_role JOIN sys_role` 改为 `system_user.role_id → system_role`。验收：登录 admin 返回 admin 角色，root 返回 super_admin
- [x] 4.2 更新 auth 相关 Mapper XML 表名。验收：`grep -rn "sys_user\|sys_role" spring-cloud-alibaba/spring-cloud-auth/src/main` 无旧表名

## 5. 前端

- [x] 5.1 更新前端角色常量与类型（ADMIN/USER/AUTHOR → admin/user/super_admin）在 `packages/api`、`packages/types` 与用户管理页。验收：`pnpm typecheck` 通过
- [x] 5.2 走通 admin 登录 → 管理菜单（统计/审核/用户管理）可见；user 登录 → 仅个人菜单。验收：浏览器实测两账号

## 6. 重建与验收

- [x] 6.1 `docker compose -f script/docker/docker-compose.yml down -v && up -d` 清卷重建，重放 03-nacos-config.sql。验收：容器启动无初始化错误
- [x] 6.2 启动 auth/system/gateway/blog，确认 Flyway 迁移成功、服务注册 Nacos。验收：`mvn spring-boot:run -pl ...` 各服务日志无迁移异常
- [x] 6.3 执行 seed.sql 并登录验证 admin/root/alice01 三角色。验收：admin 走管理菜单、alice01 发文章、root 全量
- [x] 6.4 全仓 grep 验收：`grep -rn "sys_user\|sys_role\|dept\|t_article\|t_comment\|t_like\|monitor_metric\|biz_operation_log\|portal_content\|sca_system\|sca_comment" --include=*.sql --include=*.java --include=*.xml --include=*.yml --include=*.ts --include=*.vue` 无业务残留。验收：仅历史/文档注释命中