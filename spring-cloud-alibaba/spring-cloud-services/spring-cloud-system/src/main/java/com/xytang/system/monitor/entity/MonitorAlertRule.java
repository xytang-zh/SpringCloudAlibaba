package com.xytang.system.monitor.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 监控告警规则实体（system_monitor_alert_rule）。
 *
 * <p>阈值规则：采样后按 (metric_key, operator, threshold) 比对，命中产生告警。
 * 默认种子：CPU>90%（严重）、内存>85%（警告），可经管理接口增删改。</p>
 */
@Data
@TableName("system_monitor_alert_rule")
public class MonitorAlertRule implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 主键 ID（雪花 ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 规则名称（如 CPU 使用率过高） */
    private String ruleName;

    /** 监控指标名 */
    private String metricKey;

    /** 比较操作符：> >= < <= */
    private String operator;

    /** 阈值（如 90 表示 90%） */
    private BigDecimal threshold;

    /** 告警级别：1=警告 2=严重 */
    private Integer level;

    /** 规则开关：1=启用 0=禁用 */
    private Integer enabled;

    /** 备注 */
    private String remark;

    /** 创建人 ID（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private Long creator;

    /** 创建时间（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新人 ID（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updater;

    /** 更新时间（MyBatis-Plus 自动填充） */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}