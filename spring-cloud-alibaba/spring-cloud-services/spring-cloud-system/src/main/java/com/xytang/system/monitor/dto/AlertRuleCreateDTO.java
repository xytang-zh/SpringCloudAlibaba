package com.xytang.system.monitor.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 告警规则新增入参。
 */
@Data
@Schema(description = "告警规则新增入参")
public class AlertRuleCreateDTO {

    @NotBlank(message = "规则名称不能为空")
    @Schema(description = "规则名称", example = "CPU 使用率过高")
    private String ruleName;

    @NotBlank(message = "监控指标不能为空")
    @Schema(description = "监控指标名（与 monitor_metric.metric_key 对齐）", example = "cpu_usage")
    private String metricKey;

    @NotBlank(message = "比较操作符不能为空")
    @Schema(description = "比较操作符：> >= < <=", example = ">")
    private String operator;

    @NotNull(message = "阈值不能为空")
    @DecimalMin(value = "0", message = "阈值必须大于等于 0")
    @Schema(description = "阈值", example = "90")
    private BigDecimal threshold;

    @NotNull(message = "级别不能为空")
    @Min(value = 1, message = "级别仅支持 1=警告 2=严重")
    @Max(value = 2, message = "级别仅支持 1=警告 2=严重")
    @Schema(description = "告警级别：1=警告 2=严重", example = "2")
    private Integer level;

    @Schema(description = "规则开关：1=启用 0=禁用", example = "1")
    private Integer enabled;

    @Schema(description = "备注")
    private String remark;
}