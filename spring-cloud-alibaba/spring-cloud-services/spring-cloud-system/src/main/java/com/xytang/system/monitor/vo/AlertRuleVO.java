package com.xytang.system.monitor.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 告警规则 VO（GET /alert-rules 返回）。
 */
@Data
@Schema(description = "告警规则")
public class AlertRuleVO {

    @Schema(description = "规则 ID（雪花 ID，前端 string 接收）")
    private Long id;

    @Schema(description = "规则名称")
    private String ruleName;

    @Schema(description = "监控指标名")
    private String metricKey;

    @Schema(description = "比较操作符：> >= < <=")
    private String operator;

    @Schema(description = "阈值")
    private BigDecimal threshold;

    @Schema(description = "告警级别：1=警告 2=严重")
    private Integer level;

    @Schema(description = "规则开关：1=启用 0=禁用")
    private Integer enabled;

    @Schema(description = "备注")
    private String remark;

    @Schema(description = "更新时间")
    private LocalDateTime updateTime;
}