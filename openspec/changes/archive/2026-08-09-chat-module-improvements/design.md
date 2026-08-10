## Context

私信模块现状：代码已迁入 blog 服务（`com.xytang.blog.chat`），但 `t_chat_*` 建表脚本仍由 system 服务 `V1.4.0` Flyway 迁移创建（同库 MySQL `sca_system`）。查询路径见 `ChatServiceImpl`：会话列表 `WHERE user_a=? OR user_b=? ORDER BY last_message_time`、历史分页 `WHERE conversation_id=? ORDER BY created_time DESC`、游标增量 `WHERE conversation_id=? AND id>afterId ORDER BY id ASC`、建会话 `findOrCreateConversation`（先查后插，无冲突处理）。动机见 proposal.md - Why。

## Goals / Non-Goals

**Goals:**
- 游标增量与历史分页两条查询路径各命中对应索引，会话列表 `OR` 查询可走索引。
- 双方并发首条私信都成功，且仅一条会话。
- 表的"建表归属"收敛到实际代码归属（blog），system 迁移不再创建私信表。

**Non-Goals:**
- 不引入消息撤回/删除/消息级已读等新能力。
- 不做分库分表、不引入缓存层。
- 不为已初始化环境提供在线无损迁移（个人学习项目，环境可重建）。

## Decisions

### 决策 1：索引方案（每条查询一路索引）

| 查询 | 条件/排序 | 索引 |
|------|-----------|------|
| 历史分页 | `conversation_id=? ORDER BY created_time DESC` | `idx_conversation_time (conversation_id, created_time)`（保留） |
| 游标增量 | `conversation_id=? AND id>? ORDER BY id ASC` | `idx_conversation_id_id (conversation_id, id)`（新增） |
| 会话列表 | `user_a=? OR user_b=? ORDER BY last_message_time DESC` | `idx_user_a_time (user_a, last_message_time)` + `idx_user_b_time (user_b, last_message_time)`（新增） |

- 游标增量与分页排序字段不同（`id` vs `created_time`），单索引无法同时覆盖，故各建一个；`UNIQUE(user_a, user_b)` 保留（防重复会话 + 等值查询）。
- 替代方案：合并为 `(conversation_id, created_time, id)`——`ORDER BY id` 与等值 `id>?` 仍走不上该索引，不满足需求，弃。
- 替代方案：会话列表用单列 `user_a`/`user_b` 索引——能等值但无法消除 `last_message_time` 的 filesort，带排序列更优。

### 决策 2：并发建会话竞态（撞唯一键后重查）

`findOrCreateConversation` 保持"先查后插"，insert 增加冲突捕获：

```text
selectOne(user_a, user_b)  ──命中──> 返回既有会话
        │ miss
        ▼
insert(conversation)
        │ DuplicateKeyException（撞 UNIQUE(user_a,user_b)）
        ▼
selectOne(user_a, user_b)  ──> 返回对方已建会话   （复用）
```

- 依赖 MySQL InnoDB 唯一键冲突的阻塞语义：第二个 insert 会等待第一个事务提交后才抛 1062，故捕获异常时对方会话必然已提交，重查必命中。
- 事务边界：`DuplicateKeyException` 在 `@Transactional send()` 方法内被精确捕获且不向外抛，Spring 事务拦截器不会标记 rollback-only，当前事务后续的消息写入与会话元数据更新照常提交。
- 替代方案 A：`INSERT ... ON DUPLICATE KEY UPDATE`——MyBatis-Plus 默认 insert 不支持，需自定义 SQL，破坏"实体注解即映射"的简洁性，弃。
- 替代方案 B：`synchronized` / 分布式锁串行化建会话——单库唯一键已保证一致性，锁是多余开销且违反"禁止 synchronized 跨 JVM"红线，弃。
- 注释需说明：捕获的 `DuplicateKeyException` 仅可能来自会话唯一键（雪花主键不重复），符合"精确捕获"红线。

### 决策 3：迁移脚本挪位（重建式，非在线迁移）

- system `V1.4.0` 改为仅创建 `t_message`（站内通知归属 system）；`t_chat_*` 两表移至 blog mysql 迁移目录新增 `V1.3.0__create_chat_tables.sql`（DDL 含决策 1 全部索引）。
- 全新环境：system 建 `t_message`，blog 建 `t_chat_*`，各表单一 owner，无重复建表。
- 已初始化环境：修改后的 system `V1.4.0` checksum 与历史记录不一致，启动会报 `Migration checksum mismatch`——这是"需要重建"的信号，按 Migration Plan 处理。

## Risks / Trade-offs

- 新增索引带来写入放大 → 私信写入量小（个人博客），且未读自增本就更新会话行，索引开销可忽略。
- 已初始化环境私信数据在重建/手动 DROP 后丢失 → 迁移前可用 `mysqldump` 备份两表；学习项目数据可重建，接受。
- 竞态处理依赖 InnoDB 唯一键阻塞语义 → 本项目固定 MySQL（`sca_system`），PG 行为一致，跨库风险低。

## Migration Plan

已初始化环境二选一：

1. **重建（推荐）**：`docker compose -f script/docker/docker-compose.yml down -v` 后重新 `up -d`，重新导入初始化 SQL，两库干净重建。
2. **手动**（保留其余数据）：
   - 备份：`mysqldump sca_system t_chat_conversation t_chat_message > chat_backup.sql`（可选）
   - 停 blog/system 服务后执行：`DROP TABLE t_chat_conversation, t_chat_message;`
   - 对 system 执行 `flyway repair`（刷新已修改的 `V1.4.0` checksum，`t_message` 已存在无需重建）
   - 启动 blog，其 mysql 侧 Flyway 检测到未执行的 `V1.3.0` → 以新 DDL 重建两表

## Open Questions

无。