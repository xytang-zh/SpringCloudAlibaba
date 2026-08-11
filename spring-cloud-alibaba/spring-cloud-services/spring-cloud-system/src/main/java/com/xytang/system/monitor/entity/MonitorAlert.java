package com.xytang.system.monitor.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xytang.system.enums.AlertStatus;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 监控告警记录实体（system_monitor_alert）。
 *
 * <p>超阈值写入（status=1 active），指标回落后由 AlertEvaluator 改 status=2 recovered。
 * rule_name/threshold 冗余快照，规则后续删除仍可读历史告警。</p>
 */
@Data
@TableName("system_monitor_alert")
public class MonitorAlert implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 主键 ID（雪花 ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 触发规则的 ID（monitor_alert_rule.id） */
    private Long ruleId;

    /** 规则名称（冗余快照） */
    private String ruleName;

    /** 指标名 */
    private String metricKey;

    /** 触发节点标识 */
    private String nodeKey;

    /** 触发时的指标值 */
    private BigDecimal metricValue;

    /** 规则的阈值 */
    private BigDecimal threshold;

    /** 告警级别：1=警告 2=严重 */
    private Integer level;

    /** 状态（AlertStatus 枚举：ACTIVE/RECOVERED，存 VARCHAR 字符码） */
    private AlertStatus status;

    /** 告警触发时间 */
    private LocalDateTime alertTime;

    /** 恢复时间（未恢复为 null） */
    private LocalDateTime recoverTime;

    /** 创建时间（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}