## Purpose

定义 sca-fullstack-lab 数据库与表命名规范及表结构基线：库名=模块名、表前缀=模块末词，明确三库各自的表清单、重命名映射、冗余表删除清单与三角色等级权限模型，使数据库结构可读、可扩展、与模块职责对齐。

## ADDED Requirements

### Requirement: 数据库按模块独立划分

每个后端业务模块 SHALL 拥有独立数据库，库名 SHALL 与模块名一致：`spring-cloud-system`（system/auth 服务）、`spring-cloud-blog`（blog 服务 MySQL 侧）、`spring-cloud-comment`（blog 服务 PG 侧评论库）。任一库 SHALL 只存放归属该模块的表，不得与其他模块业务表混置。

#### Scenario: 系统库独立

- **WHEN** 检查 MySQL 实例
- **THEN** 存在 `spring-cloud-system` 与 `spring-cloud-blog` 两个独立库；`spring-cloud-system` 中不存在 blog 业务表（如 blog_article），`spring-cloud-blog` 中不存在 RBAC 表（如 system_user）

#### Scenario: 评论库独立

- **WHEN** 检查 PostgreSQL 实例
- **THEN** 存在 `spring-cloud-comment` 库，只含评论相关表（blog_comment、blog_comment_like、blog_es_sync_task）

### Requirement: 表前缀与模块末词一致

表名 SHALL 以所属模块名的最后一个单词为前缀：system 模块表为 `system_*`，blog 模块表为 `blog_*`。禁止 `sys_`/`t_`/`monitor_`/`biz_`/`es_`/`portal_` 等历史前缀。

#### Scenario: system 前缀合规

- **WHEN** 检查 `spring-cloud-system` 库
- **THEN** 用户/角色/菜单/监控/日志表均以 `system_` 开头（system_user、system_role、system_menu、system_role_menu、system_monitor_metric、system_monitor_alert_rule、system_monitor_alert、system_operation_log_202608）

#### Scenario: blog 前缀合规

- **WHEN** 检查 `spring-cloud-blog` 库
- **THEN** 文章/互动/社交/私信表均以 `blog_` 开头（blog_article、blog_like、blog_favorite、blog_column、blog_column_subscribe、blog_follow、blog_message、blog_chat_conversation、blog_chat_message、blog_es_sync_task）

### Requirement: 表清单与重命名映射

重构 SHALL 按下列映射对既有表重命名，其余表删除或保留：

- **spring-cloud-system 库**：`sys_user→system_user`、`sys_role→system_role`、`sys_menu→system_menu`、`sys_role_menu→system_role_menu`、`monitor_metric→system_monitor_metric`、`monitor_alert_rule→system_monitor_alert_rule`、`monitor_alert→system_monitor_alert`、`biz_operation_log_202608→system_operation_log_202608`；`t_follow→blog_follow`、`t_message→blog_message` 迁移至 spring-cloud-blog 库。
- **spring-cloud-blog 库**：`t_article→blog_article`、`t_like_record→blog_like`、`t_favorite→blog_favorite`、`t_column→blog_column`、`t_column_subscribe→blog_column_subscribe`、`t_chat_conversation→blog_chat_conversation`、`t_chat_message→blog_chat_message`、`es_sync_task→blog_es_sync_task`。
- **spring-cloud-comment 库**：`t_comment→blog_comment`、`t_comment_like→blog_comment_like`、`es_sync_task→blog_es_sync_task`。

#### Scenario: 重命名完整

- **WHEN** 对照映射检查三库
- **THEN** 每个源表都存在对应新表名，且旧表名（sys_user、t_article、t_comment 等）不再存在

### Requirement: 冗余表删除

以下冗余/待裁剪表 SHALL 被删除，不再存在于任何库：`sys_dept`、`sys_dict`、`sys_param`、`sys_notice`、`sys_oauth2_client`、`sys_role_dept`、`sys_user_role`、`portal_content`。

#### Scenario: 冗余表已删除

- **WHEN** 检查三库全部表
- **THEN** 8 张冗余表均不存在，`spring-cloud-blog` 库中不存在 `portal_content`，`spring-cloud-system` 库中不存在 `sys_user_role`

### Requirement: 角色表三角色等级模型

`system_role` SHALL 仅保留三个内置角色：`super_admin`（角色名「超级管理员」，`permission_level=999`）、`admin`（「管理员」，`permission_level=99`）、`user`（「用户」，`permission_level=10`），数值越大权限越高。角色表 SHALL 包含字段：`id`（雪花主键）、`role_code`（角色编码，唯一）、`role_name`（角色名称）、`permission_level`（权限等级）、`sort`（排序）、`status`（1=正常 2=禁用）、`remark`（备注）及审计字段（creator/create_time/updater/update_time/version/deleted）。SHALL 删除 `data_scope` 字段（部门语义已移除）。

#### Scenario: 三角色内置

- **WHEN** 查询 `system_role` 表种子数据
- **THEN** 存在 super_admin/admin/user 三行，permission_level 分别为 999/99/10，role_code 唯一

#### Scenario: 字段合规

- **WHEN** 检查 `system_role` 表结构
- **THEN** 含 role_code、role_name、permission_level、sort、status、remark 及审计字段，不含 data_scope 字段

### Requirement: 用户表单角色

`system_user` SHALL 通过 `role_id` 字段关联唯一角色（逻辑引用 `system_role.id`，不加物理外键约束）；SHALL 删除 `dept_id` 字段。用户角色码 SHALL 由 `role_id` 关联 `system_role.role_code` 得出，不再依赖 `sys_user_role` 关联表。

#### Scenario: 用户表结构

- **WHEN** 检查 `system_user` 表结构
- **THEN** 含 `role_id BIGINT` 字段、无 `dept_id` 字段、无物理外键指向 system_role

#### Scenario: 角色关联可查询

- **WHEN** 查询某用户（如 admin）的 role_id 并关联 system_role
- **THEN** 返回其在 system_role 中对应的 role_code（如 admin）与 permission_level（99）

### Requirement: 权限等级继承

角色权限 SHALL 遵循等级继承：对于 `permission_level = L` 的用户，其可见菜单/权限点 SHALL 为所有 `permission_level ≤ L` 的角色通过 `system_role_menu` 绑定菜单的并集，高等级角色自动包含低等级角色全部权限。AUTHOR 角色 SHALL 被删除，其原角色-菜单绑定 SHALL 迁移至 `user` 角色。

#### Scenario: 等级继承并集

- **WHEN** 查询 admin（level 99）用户的菜单列表
- **THEN** 返回 admin 自身绑定菜单与 user（level 10）绑定菜单的并集，不包含 super_admin（level 999）独有菜单

#### Scenario: 超管全量可见

- **WHEN** 查询 super_admin（level 999）用户的菜单列表
- **THEN** 返回所有角色绑定菜单的并集，即全量菜单

#### Scenario: 低等级仅见自身

- **WHEN** 查询 user（level 10）用户的菜单列表
- **THEN** 仅返回 user 角色绑定菜单，不包含 admin/super_admin 独有菜单

### Requirement: 字段注释与枚举可读

所有表字段 SHALL 具有清晰字段注释；枚举字段（`status`、`permission_level`、`event_type`、`msg_type`、`sync_status` 等）SHALL 在注释中列出全部取值与含义，禁止无注释的枚举。

#### Scenario: 枚举注释完整

- **WHEN** 检查任一含枚举字段的表（如 system_user.status、blog_message.event_type、blog_chat_message.msg_type）
- **THEN** 字段注释包含取值枚举（如 status「1=正常 2=禁用」），无需查询代码即可理解取值含义