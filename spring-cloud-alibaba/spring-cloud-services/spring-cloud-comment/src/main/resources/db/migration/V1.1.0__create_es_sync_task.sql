-- ============================================================
-- spring-cloud-comment V1.1.0：ES 同步本地消息表 es_sync_task（双写兜底）
-- PostgreSQL 方言，目标库 sca_comment（comment 服务数据源已切 PG）
-- 本阶段 spring.flyway.enabled=false（TASK-02 启用 Flyway 后自动迁移），
-- 当前需手动执行：docker exec -i sca-postgres psql -U postgres -d sca_comment -f /dev/stdin < 本文件
--
-- 结构对齐 todolist/00-总览 §4.1 共享契约（TASK-01 建表、TASK-02 只读补偿），
-- 字段语义与 MySQL 版一致，仅方言差异（SMALLINT ↔ TINYINT、TIMESTAMP ↔ DATETIME、COMMENT ON）
-- ============================================================

CREATE TABLE IF NOT EXISTS es_sync_task (
    id          BIGINT       NOT NULL PRIMARY KEY,
    biz_type    VARCHAR(20)  NOT NULL,
    biz_id      BIGINT       NOT NULL,
    action      VARCHAR(10)  NOT NULL,
    sync_status SMALLINT     NOT NULL DEFAULT 0,
    retry_count INT          NOT NULL DEFAULT 0,
    last_error  VARCHAR(500),
    create_time TIMESTAMP    NOT NULL,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE  es_sync_task IS 'ES 同步任务表（本地消息表兜底）';
COMMENT ON COLUMN es_sync_task.id          IS '雪花 ID';
COMMENT ON COLUMN es_sync_task.biz_type    IS '业务类型：article / comment';
COMMENT ON COLUMN es_sync_task.biz_id      IS '业务主键（文章/评论 ID）';
COMMENT ON COLUMN es_sync_task.action      IS '动作：CREATE / UPDATE / DELETE';
COMMENT ON COLUMN es_sync_task.sync_status IS '同步状态：0=pending 1=success 2=failed';
COMMENT ON COLUMN es_sync_task.retry_count IS '重试次数';
COMMENT ON COLUMN es_sync_task.last_error  IS '最近一次失败原因';
COMMENT ON COLUMN es_sync_task.create_time IS '创建时间';
COMMENT ON COLUMN es_sync_task.update_time IS '更新时间';

CREATE INDEX IF NOT EXISTS idx_sync_status_time ON es_sync_task (sync_status, create_time);
CREATE INDEX IF NOT EXISTS idx_sync_biz ON es_sync_task (biz_type, biz_id);