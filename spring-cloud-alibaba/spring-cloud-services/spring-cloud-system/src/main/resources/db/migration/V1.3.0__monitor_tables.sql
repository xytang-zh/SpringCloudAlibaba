-- ============================================================
-- 服务器监控表初始化脚本（add-server-monitor 变更）
-- 采集来源：system 服务 OSHI 主机指标 + Nacos 发现各服务 /actuator/prometheus 应用指标
-- 说明：本脚本在 MySQL sca_system 库执行，遵循仓库标准 SQL 约定（避免 MySQL 私有函数）
-- ============================================================

-- ===== 1. monitor_metric 指标时序表 =====
-- 每 10s 采样一次，保留 7 天（每日清理任务删除过期行）
CREATE TABLE IF NOT EXISTS monitor_metric (
    id           BIGINT         NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    node_type    VARCHAR(16)    NOT NULL                          COMMENT '节点类型：host=主机 app=微服务实例',
    node_key     VARCHAR(64)    NOT NULL                          COMMENT '节点标识（host=本机；app={服务名}:{ip}:{port}）',
    metric_key   VARCHAR(64)    NOT NULL                          COMMENT '指标名（cpu_usage/memory_usage/disk_usage/network_in/network_out/thread_count/jvm_heap_used_bytes/jvm_gc_count/http_requests_total）',
    metric_value DECIMAL(12,2)  NOT NULL                          COMMENT '指标值（字节类指标存原始数值，前端按需换算）',
    sample_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '采样时间',
    create_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '写入时间',
    PRIMARY KEY (id),
    KEY idx_metric_node_key_time (node_key, metric_key, sample_time),
    KEY idx_metric_key_time (metric_key, sample_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- ===== 2. monitor_alert_rule 告警规则表 =====
-- 阈值规则：采样后按 (metric_key, operator, threshold) 比对，命中产生告警
CREATE TABLE IF NOT EXISTS monitor_alert_rule (
    id           BIGINT        NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    rule_name    VARCHAR(64)   NOT NULL                          COMMENT '规则名称（如 CPU 使用率过高）',
    metric_key   VARCHAR(64)   NOT NULL                          COMMENT '监控指标名（与 monitor_metric.metric_key 对齐）',
    operator     VARCHAR(8)    NOT NULL DEFAULT '>'             COMMENT '比较操作符：> >= < <=' ,
    threshold    DECIMAL(12,2) NOT NULL                          COMMENT '阈值（如 90 表示 90%）',
    level        SMALLINT      NOT NULL DEFAULT 1                COMMENT '告警级别：1=警告 2=严重',
    enabled      SMALLINT      NOT NULL DEFAULT 1                COMMENT '规则开关：1=启用 0=禁用',
    remark       VARCHAR(255)  NULL                              COMMENT '备注',
    creator      BIGINT        NULL                              COMMENT '创建人 ID',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater      BIGINT        NULL                              COMMENT '更新人 ID',
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_alert_rule_metric (metric_key)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- ===== 3. monitor_alert 告警记录表 =====
-- 超阈值写入（status=1 active）；指标回落改 status=2 recovered
CREATE TABLE IF NOT EXISTS monitor_alert (
    id           BIGINT        NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    rule_id      BIGINT        NOT NULL                          COMMENT '触发规则的 ID（monitor_alert_rule.id）',
    rule_name    VARCHAR(64)   NOT NULL                          COMMENT '规则名称（冗余快照，规则删除后仍可读）',
    metric_key   VARCHAR(64)   NOT NULL                          COMMENT '指标名',
    node_key     VARCHAR(64)   NOT NULL                          COMMENT '触发节点标识',
    metric_value DECIMAL(12,2) NOT NULL                          COMMENT '触发时的指标值',
    threshold    DECIMAL(12,2) NOT NULL                          COMMENT '规则的阈值',
    level        SMALLINT      NOT NULL DEFAULT 1                COMMENT '告警级别：1=警告 2=严重',
    status       SMALLINT      NOT NULL DEFAULT 1                COMMENT '状态：1=告警中(active) 2=已恢复(recovered)',
    alert_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '告警触发时间',
    recover_time DATETIME      NULL                              COMMENT '恢复时间（未恢复为 NULL）',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_alert_status_time (status, alert_time),
    KEY idx_alert_metric (metric_key)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- ===== 4. 默认告警规则种子 =====
-- CPU 使用率 > 90%（严重级）、内存使用率 > 85%（警告级）
-- 固定 ID 便于升级补充规则，ON DUPLICATE KEY UPDATE 保证幂等
INSERT INTO monitor_alert_rule (id, rule_name, metric_key, operator, threshold, level, enabled, remark, creator, create_time, update_time)
VALUES (1, 'CPU 使用率过高', 'cpu_usage', '>', 90, 2, 1, '主机 CPU 使用率超过 90% 触发严重告警', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

INSERT INTO monitor_alert_rule (id, rule_name, metric_key, operator, threshold, level, enabled, remark, creator, create_time, update_time)
VALUES (2, '内存使用率过高', 'memory_usage', '>', 85, 1, 1, '主机内存使用率超过 85% 触发警告', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;