## Why

现状 `sca_system` 一个 MySQL 库同时承载 system 与 blog 两套业务表，表前缀混用 `sys_`/`t_`/`monitor_`/`biz_`/`es_`/`portal_`，命名无统一规范；且存在 8 张冗余/待裁剪表（部门、字典、参数、公告、OAuth2、角色-部门、用户-角色多对多、CMS），与「个人博客」项目定位不符。角色模型为多对多 + 4 角色（USER/AUTHOR/ADMIN/super_admin，AUTHOR 未与前端对齐），与「三角色 + 权限等级继承」的目标不符。需要一次统一的数据库结构重构：库名=模块名、表前缀=模块末词、精简冗余表、落地三角色等级模型。

## What Changes

- **数据库拆分**：MySQL `sca_system` → `spring-cloud-system`（system 表）+ `spring-cloud-blog`（blog 表）两库；PG `sca_comment` → `spring-cloud-comment`。**BREAKING**：库名全变。
- **表前缀统一**：system 模块 `system_*`、blog 模块 `blog_*`，废除 `sys_`/`t_`/`monitor_`/`biz_`/`es_`/`portal_` 混用。
- **表重命名映射**：`sys_user→system_user`、`sys_role→system_role`、`sys_menu→system_menu`、`sys_role_menu→system_role_menu`、`monitor_*→system_monitor_*`、`biz_operation_log_*→system_operation_log_*`；`t_article→blog_article`、`t_like_record→blog_like`、`t_favorite→blog_favorite`、`t_column→blog_column`、`t_column_subscribe→blog_column_subscribe`、`t_follow→blog_follow`、`t_message→blog_message`、`t_chat_conversation→blog_chat_conversation`、`t_chat_message→blog_chat_message`、`es_sync_task→blog_es_sync_task`（MySQL 与 PG 两库同名）；PG `t_comment→blog_comment`、`t_comment_like→blog_comment_like`。
- **删除 8 张冗余表**：`sys_dept`、`sys_dict`、`sys_param`、`sys_notice`、`sys_oauth2_client`、`sys_role_dept`、`sys_user_role`、`portal_content`。
- **角色表重构**：`system_role` 改为 `super_admin(999)` / `admin(99)` / `user(10)` 三角色 + `permission_level` 等级字段，删除 `data_scope`（部门语义失效）。
- **用户表改造**：`system_user` 删除 `dept_id`、新增 `role_id`（单角色，逻辑引用、不加物理外键）。
- **权限继承**：`system_role_menu` 保留，查询时按「用户角色等级 ≥ 菜单绑定角色等级」合并菜单，高等级角色自动继承低等级角色已绑定菜单。**BREAKING**：AUTHOR 角色删除，其角色-菜单绑定迁移至 `user` 角色。
- **同步更新**：Nacos 数据源 URL、docker-compose 建库、seed 种子脚本、Flyway 迁移脚本、全部 Java 实体/Mapper 表名注解。

## Capabilities

### New Capabilities

- `db-schema-convention`: 定义数据库与表命名规范（库名=模块名、表前缀=模块末词）、库拆分方案、表清单与重命名映射、冗余表删除清单、三角色等级权限模型、用户表 `role_id` 单角色契约。

### Modified Capabilities

- `stp-permission`: 角色模型由「多对多 + 4 角色」改为「三角色 + `permission_level` 等级继承」，StpInterface 的角色/权限查询与缓存逻辑随之变更。
- `comment-postgres`: 评论库由 `sca_comment` 更名 `spring-cloud-comment`，评论表更名 `blog_comment` / `blog_comment_like` / `blog_es_sync_task`。
- `script-directory`: 初始化脚本按新库名与新表名调整执行目标。
- `project-structure`: 数据源按模块拆分（system 库 / blog 库 / comment 库），各服务职责边界与数据库归属对齐。

## Impact

- **脚本**：`script/sql/mysql/03-nacos-config.sql`（数据源 URL）、`script/sql/postgres/01-spring-cloud-comment.sql`（库名）、`script/sql/mysql/seed.sql`（新表名/新角色）、`script/docker/docker-compose.yml`（`MYSQL_DATABASE` 建库）。
- **迁移脚本**：`spring-cloud-system` 的 Flyway V1.0.0~V1.5.0、`spring-cloud-blog` 的 MySQL/PG 双方言迁移脚本，全部按新表名重建。
- **Java 代码**：`spring-cloud-auth`、`spring-cloud-system`、`spring-cloud-blog` 的实体类、Mapper XML、Service 中的表名与字段名注解、角色码常量。
- **数据源配置**：Nacos 中 auth/system/blog 三处 `jdbc:mysql://.../sca_system` 与 blog 一处 `jdbc:postgresql://.../sca_comment` 指向新库。
- **前端**：经 API 层访问，无直接表结构依赖；角色/菜单相关类型（超级管理员/管理员）常量需同步角色名。

## Non-goals

- 不新增分类/标签、登录日志等表（现状保持，后续按需引入）。
- 不实现数据权限（T018 数据范围拦截器保持空壳）。
- 不迁移存量数据：以「全新初始化 + 种子数据」为准，存量开发数据由用户自行决定处置。
- 不改变 MongoDB `sca_log` 集合结构与 ES 索引结构。
- 不触碰 Nacos、XXL-JOB 自身库的表结构。