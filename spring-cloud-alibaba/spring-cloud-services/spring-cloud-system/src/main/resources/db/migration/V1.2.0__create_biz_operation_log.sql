-- ============================================================
-- spring-cloud-system 操作日志冷表（按月分表模板）
-- 由 XXL-JOB OperationLogArchiveJob 将 MongoDB operation_log 旧数据按月归档
-- 本迁移仅建当月表（202608）作为模板；后续月份由任务动态 CREATE TABLE IF NOT EXISTS
-- 字段对齐 com.xytang.common.mongo.document.OperationLogDoc，另加 mongo_id 唯一键保证幂等
-- ============================================================

CREATE TABLE IF NOT EXISTS biz_operation_log_202608 (
    id             BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    mongo_id       VARCHAR(64)  NOT NULL                          COMMENT 'MongoDB 源文档 _id（幂等唯一键）',
    trace_id       VARCHAR(64)  NULL                              COMMENT '链路追踪 ID（X-Trace-Id）',
    user_id        BIGINT       NULL                              COMMENT '操作人 ID（X-Login-Id）',
    username       VARCHAR(64)  NULL                              COMMENT '操作人用户名',
    module         VARCHAR(64)  NULL                              COMMENT '所属模块（如 system/user）',
    action         VARCHAR(64)  NULL                              COMMENT '动作描述（如 新增/删除）',
    request_method VARCHAR(16)  NULL                              COMMENT 'HTTP 方法（GET/POST/...）',
    request_uri    VARCHAR(255) NULL                              COMMENT '请求 URI',
    params         TEXT         NULL                              COMMENT '参数摘要（敏感字段已脱敏 JSON）',
    result_msg     VARCHAR(500) NULL                              COMMENT '结果消息（成功/失败摘要）',
    cost_ms        BIGINT       NULL                              COMMENT '耗时（毫秒）',
    ip             VARCHAR(64)  NULL                              COMMENT '来源 IP',
    create_time    DATETIME     NOT NULL                          COMMENT '操作时间（归档依据）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_biz_op_log_mongo_id (mongo_id),
    KEY idx_biz_op_log_create_time (create_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '操作日志冷表（按月，202608 模板）';