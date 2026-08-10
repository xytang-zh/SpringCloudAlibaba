## Context

见 proposal.md - Why。当前约束：

- 业务表全部由服务 Flyway 创建：system 服务默认 Flyway（history 表 `flyway_schema_history_system`）；blog 服务经 `BlogFlywayConfig` 手动管理双 Flyway（MySQL 侧 history `flyway_schema_history_blog`、PG 侧 history `flyway_schema_history_comment`）
- 数据源 URL 全部在 Nacos 配置快照（`script/sql/mysql/03-nacos-config.sql`），本地 application.yml 不含数据库地址
- MySQL 官方镜像 `MYSQL_DATABASE` 只能建一个初始库；`docker-entrypoint-initdb.d` 只遍历直接子文件
- 学习项目，存量数据以 `seed.sql` 种子为主，无生产数据负担
- 菜单查询链路：system 服务 `MenuController`（`/menus/public`、`/menus/my`、`/menus/routes`）→ 前端动态路由 + 侧边栏；鉴权链路：auth 的 StpInterface → Dubbo → system `UserRpcService` → Redis 缓存角色/权限码

目标拓扑：

```
                    ┌─────────────────────────── MySQL ───────────────────────────┐
  auth / system ──► │  spring-cloud-system                                       │
                    │  system_user system_role system_menu system_role_menu      │
                    │  system_monitor_* system_operation_log_YYYYMM              │
                    ├────────────────────────────────────────────────────────────┤
  blog (master) ──► │  spring-cloud-blog                                          │
                    │  blog_article blog_column blog_column_subscribe blog_like  │
                    │  blog_favorite blog_follow blog_message                    │
                    │  blog_chat_conversation blog_chat_message blog_es_sync_task│
                    └────────────────────────────────────────────────────────────┘
  blog (comment) ─► ┌─────────────────────────── PostgreSQL ─────────────────────┐
                    │  spring-cloud-comment                                      │
                    │  blog_comment blog_comment_like blog_es_sync_task          │
                    └────────────────────────────────────────────────────────────┘
```

## Goals / Non-Goals

**Goals:**
- 三库独立、命名统一，迁移脚本与种子数据可一键重建可运行环境
- 三角色等级模型（super_admin 999 / admin 99 / user 10）在「菜单可见性 + 接口鉴权 + 权限码」三处语义一致
- 全仓不再残留旧表名（`sys_`/`t_`/`monitor_`/`biz_`/`es_`/`portal_`）

**Non-Goals:**
- 不迁移存量数据（清库重建，由 Non-goal 声明背书）
- 不实现数据权限、分类/标签等新表
- 不做跨库事务/双写方案（评论计数跨库回写沿用现有 Redis + XXL-JOB 方案）

## Decisions

### D1: 全新初始化代替 RENAME 迁移

**选择**：重写各服务 Flyway 迁移脚本为新的 V1.0.0（新表名 + 新字段 + 三角色种子），配合 `docker compose down -v` 清库重建，不写 `RENAME TABLE` 迁移脚本。

**理由**：本次变更同时包含（a）MySQL 一拆二（b）跨库搬表（t_follow/t_message 从 system 库迁至 blog 库）（c）删 8 表（d）改字段。若用 RENAME 方案，跨库搬表需 `CREATE TABLE ... SELECT` + 删旧表，风险与工作量远高于清库重建；学习项目无存量数据负担。

**替代方案**：逐表 RENAME + 数据搬运 —— 仅在需要保留存量数据时值得，本项目排除。

### D2: MySQL 双业务库的创建方式

**选择**：扩展 `script/sql/mysql/01-nacos-db.sh`（建库 shell 脚本），在创建 `nacos` 库的同时 `CREATE DATABASE IF NOT EXISTS` 创建 `spring-cloud-system` 与 `spring-cloud-blog`；PG 由 `script/sql/postgres/01-spring-cloud-comment.sql` 改为创建 `spring-cloud-comment`。

**理由**：官方镜像 `MYSQL_DATABASE` 单值，无法一次建两库；`.sh` 脚本已被 initdb 执行，是自然的扩展点。Nacos 建库脚本职责扩为「基础设施 + 业务库」建库，符合脚本目录规范（业务表仍由 Flyway 建，本目录只建库）。

### D3: 权限等级继承的实现位置

**选择**：菜单可见性与权限码统一按「角色等级并集」计算：

```
用户 role_id → system_role.permission_level = L
可见菜单 = SELECT DISTINCT rm.menu_id FROM system_role_menu rm
          JOIN system_role r ON rm.role_id = r.id
          WHERE r.permission_level <= L
权限码   = 各 role_code ∈ {level ≤ L 的角色} 的常量映射并集
```

- system 服务 `MenuServiceImpl`（`/menus/my`、`/menus/routes`）按上述 SQL 过滤 `menu_scope=2` 的个人菜单
- system 服务 `UserRpcService` 的权限码查询按并集返回；auth 侧 StpInterface 缓存逻辑不变（缓存键不变，TTL 不变）
- 超管通道（loginId=0，凭据在 Nacos）不落库，仍返回全量角色/权限

**理由**：等级并集在 SQL 层一次性完成，无需为每层角色复制 role_menu 数据；新增低等级角色不触发高等级数据变更。

**替代方案**：物化继承（把低等级绑定复制到高等级）——数据冗余、维护易错，弃用。

### D4: 字段调整清单

- `system_user`：删除 `dept_id`（含 `idx_system_user_dept_id` 索引）；新增 `role_id BIGINT`（注释「角色ID，逻辑引用 system_role.id，单角色」，新增 `idx_system_user_role_id`）；其余字段不变
- `system_role`：删除 `data_scope`（含 `idx_system_role_data_scope`）；新增 `permission_level INT`（注释「权限等级：999=超级管理员 99=管理员 10=用户，高等级包含低等级全部权限」）；role_code/role_name 保留
- 内置角色 id 分配：`super_admin=1`、`admin=2`、`user=3`（与旧种子 id 对齐，减少前端/配置硬编码翻新成本）
- 全部枚举字段注释统一为「数值=含义 数值=含义」格式（如 system_user.status「1=待激活 2=正常 3=禁用 4=锁定 5=已删除」）

### D5: 服务连接矩阵与配置同步

| 服务 | master 数据源 | comment 数据源 |
|------|--------------|----------------|
| auth | `jdbc:mysql://127.0.0.1:3306/spring-cloud-system` | — |
| system | 同上 | — |
| blog | `jdbc:mysql://127.0.0.1:3306/spring-cloud-blog` | `jdbc:postgresql://127.0.0.1:5432/spring-cloud-comment` |

同步点：`03-nacos-config.sql`（auth/system/blog 三处 master URL + blog 一处 comment URL）、`docker-compose.yml`（mysql 挂载列表不加新脚本，01-nacos-db.sh 已覆盖建库）、`seed.sql` / `fix-mojibake.sql` 的 `USE` 目标。

### D6: 种子数据与示例账号

`seed.sql` 重写：`system_user` 直接写 `role_id`（root→super_admin、admin→admin、alice01/bobuser/caroluser→user）；`system_role` 三行内置角色；`system_role_menu` 中原 AUTHOR 角色的绑定迁移至 user 角色，admin 附管理菜单，super_admin 附全量；文章/专栏/互动种子表名全部换新。密码统一 `Admin@123`（Argon2id）不变。

### D7: 社交模块（关注/站内消息）迁入 blog 服务

实施中确认：`blog_follow`/`blog_message` 表在 spring-cloud-blog 库，而 follow/message/notification 的全部表读写代码原在 system 服务（system 只连 spring-cloud-system 库，无法访问这两张表）。经用户决策，将社交模块整体迁入 blog 服务（`com.xytang.blog.social`）：

- 迁入类：Follow/Message 实体与 Mapper、FollowService(Impl)、NotificationService(Impl)、FollowController/NotificationController、NotificationRpcServiceImpl（Dubbo provider）
- 用户数据访问：blog 无法直连 system_user，统一经 `SocialRpcService.getBriefByIds`（Dubbo，provider 仍留 system）获取；`UserBriefDTO` 扩展 username/bio
- RPC 契约调整：`SocialRpcService` 移除 `isFollowing`（改由 blog 本地 FollowService 承担），`ChatServiceImpl` 的私信关注校验改为本地注入
- 通知调用去 Dubbo：Article/Column/Comment 三个消费者的 `@DubboReference NotificationRpcService` 改为本地注入 `NotificationService`（避免 blog 自引用同接口）
- API 路径：关注/消息接口由 `/api/system/*` 迁至 `/api/blog/*`（前端 user.ts/message.ts 同步），用户 CRUD 仍留 `/api/system/users`

## Risks / Trade-offs

- [清库重建丢失历史操作/评论数据] → 学习项目可接受（Non-goal 声明）；`docker compose down -v` 前提示用户备份
- [前端角色常量与后端不一致（如前端仍用 ADMIN/USER）] → 同步修改前端 `packages/api` 类型与动态路由过滤逻辑，验收时用 admin 账号登录走通管理页
- [blog 双 Flyway history 表名冲突或残留旧版本] → 保持 `BlogFlywayConfig` 分离 history 表（`flyway_schema_history_blog`/`flyway_schema_history_comment`），清库后 history 表一并清空，V1.0.0 从零开始
- [操作日志按月分表（`system_operation_log_YYYYMM`）与 monitor 表 SQL 表名遗漏] → 实现后全仓 grep 旧表名（`sys_`、`t_article`、`monitor_metric` 等）验收，确保无残留
- [监控采样/归档任务在库重建窗口写入失败] → 重建窗口内不启动业务服务，重建完成后先启动 system/blog 再开 XXL-JOB

## Migration Plan

1. 修改 `03-nacos-config.sql` 数据源 URL → 重放 Nacos 配置（`docker exec -i sca-mysql mysql < 03-nacos-config.sql`）
2. 重写各服务 Flyway 迁移脚本（system MySQL V1.0.0、blog MySQL V1.0.0、blog PG V1.0.0）与 `seed.sql`
3. 修改 `01-nacos-db.sh`（建双库）与 `01-spring-cloud-comment.sql`（建 spring-cloud-comment）
4. `docker compose down -v && docker compose up -d` 清卷重建
5. 启动 auth/system/blog 完成 Flyway 建表
6. 执行 `seed.sql`（utf8mb4 连接）
7. 全仓 grep 旧表名/旧库名验收，登录 admin 账号验证管理菜单与审核接口

**回滚**：git revert 全部变更 + 清卷重建 + 重放旧 Nacos 配置快照。

## Open Questions

无（所有影响方案结构的决策已与用户确认：库划分、单角色、AUTHOR 处置、等级继承落地方式、表前缀归属、双库 es_sync_task 命名、不新增表、follow/message 归属为「代码迁入 blog」）。