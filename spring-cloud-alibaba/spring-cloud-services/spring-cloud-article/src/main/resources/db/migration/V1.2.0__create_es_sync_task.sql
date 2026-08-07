-- ============================================================
-- spring-cloud-article V1.2.0：ES 同步本地消息表 es_sync_task（双写兜底）
-- 由服务启动时 Flyway 自动迁移执行（Nacos 配置 flyway.enabled=true），因此脚本必须幂等，
-- 可重复执行不报错（索引用 information_schema 判断 + 动态 SQL 幂等创建，
-- 不使用 MySQL 不支持的 DROP INDEX IF EXISTS / CREATE INDEX IF NOT EXISTS）。
--
-- 结构对齐 todolist/00-总览 §4.1 共享契约（TASK-01 建表、TASK-02 只读补偿）：
--   TASK-02 的 XXL-JOB 补偿任务扫描 sync_status=0/2 且 retry_count < N 的记录重试
-- ============================================================

CREATE TABLE IF NOT EXISTS es_sync_task (
    id          BIGINT       NOT NULL PRIMARY KEY COMMENT '雪花 ID',
    biz_type    VARCHAR(20)  NOT NULL COMMENT '业务类型：article / comment',
    biz_id      BIGINT       NOT NULL COMMENT '业务主键（文章/评论 ID）',
    action      VARCHAR(10)  NOT NULL COMMENT '动作：CREATE / UPDATE / DELETE',
    sync_status TINYINT      NOT NULL DEFAULT 0 COMMENT '同步状态：0=pending 1=success 2=failed',
    retry_count INT          NOT NULL DEFAULT 0 COMMENT '重试次数',
    last_error  VARCHAR(500) NULL COMMENT '最近一次失败原因',
    create_time DATETIME     NOT NULL COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间'
) ENGINE = InnoDB
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci COMMENT 'ES 同步任务表（本地消息表兜底）';

-- 补偿任务按状态扫描：pending/failed 优先，老的先补
-- MySQL 无 CREATE INDEX IF NOT EXISTS，用 information_schema 判断存在性 + 动态 SQL，做到可重复执行
SET @idx_status_exists = (SELECT COUNT(1) FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'es_sync_task' AND index_name = 'idx_sync_status_time');
SET @ddl_status = IF(@idx_status_exists = 0,
    'CREATE INDEX idx_sync_status_time ON es_sync_task (sync_status, create_time)', 'SELECT 1');
PREPARE stmt_status FROM @ddl_status;
EXECUTE stmt_status;
DEALLOCATE PREPARE stmt_status;

-- TASK-02 按业务主键去重定位（幂等同理）
SET @idx_biz_exists = (SELECT COUNT(1) FROM information_schema.statistics
    WHERE table_schema = DATABASE() AND table_name = 'es_sync_task' AND index_name = 'idx_sync_biz');
SET @ddl_biz = IF(@idx_biz_exists = 0, 'CREATE INDEX idx_sync_biz ON es_sync_task (biz_type, biz_id)', 'SELECT 1');
PREPARE stmt_biz FROM @ddl_biz;
EXECUTE stmt_biz;
DEALLOCATE PREPARE stmt_biz;