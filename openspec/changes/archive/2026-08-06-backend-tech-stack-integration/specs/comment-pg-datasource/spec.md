## Purpose

定义 comment 服务数据源切换 PostgreSQL 的服务端行为契约：评论数据落位独立 PG 库 `sca_comment`，服务启动由 Flyway 建表，评论增删改查全链路走 PG，且不依赖任何 MySQL 私有语法。

## ADDED Requirements

### Requirement: comment 服务数据源指向 PostgreSQL

comment 服务 SHALL 将主数据源配置为 PostgreSQL `sca_comment` 库（连接地址、驱动、账号），不再使用 MySQL `sca_system`；评论的增删改查 SHALL 全部作用于 PG 库中的 `t_comment` 与 `t_comment_like` 表。

#### Scenario: 数据源切换为 PG

- **WHEN** 检查 comment 服务加载的数据源配置
- **THEN** 数据源指向 `jdbc:postgresql://` 的 `sca_comment` 库，驱动为 PostgreSQL 驱动，无任何指向 MySQL `sca_system` 的配置

#### Scenario: 评论 CRUD 走 PG

- **WHEN** 对评论执行发表、列表、点赞、删除等操作
- **THEN** 数据写入/读取发生在 `sca_comment` 库，`sca_system` 库不再出现评论数据

### Requirement: comment 服务启动时 Flyway 建表

comment 服务 SHALL 在启动时启用 Flyway 自动迁移，在 `sca_comment` 库中创建 `t_comment` 与 `t_comment_like` 表（含索引与唯一约束），不依赖容器初始化脚本建业务表。

#### Scenario: 启动自动建表

- **WHEN** comment 服务连接空 PG 库 `sca_comment` 启动
- **THEN** 启动日志出现 Flyway 迁移成功，`sca_comment` 库中 Flyway 自动创建 `t_comment`、`t_comment_like` 及版本历史表

#### Scenario: 迁移脚本幂等

- **WHEN** comment 服务在表已存在的场景下再次启动
- **THEN** Flyway 不重复执行已应用的迁移，启动不报错，表结构保持一致

### Requirement: PostgreSQL 方言兼容

comment 服务的数据访问层 SHALL 使用标准 SQL，不依赖 MySQL 私有函数与语法（如 `IFNULL`、`DATE_FORMAT`、`AUTO_INCREMENT`）；MyBatis-Plus 分页（`LIMIT/OFFSET`）与雪花 ID 在 PG 上 SHALL 正常工作。

#### Scenario: 评论分页查询正常

- **WHEN** 分页查询评论列表
- **THEN** 返回正确的分页结果，`records/total/pages` 等字段与 MySQL 时代行为一致，无方言报错

#### Scenario: 标准 SQL 无私有函数

- **WHEN** 检查 comment 服务的实体/XML 中条件与函数用法
- **THEN** 均使用标准 SQL（如 `COALESCE` 替代 `IFNULL`），无 MySQL 私有函数调用