package com.xytang.system.monitor.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 告警规则更新入参（PUT 全量更新，字段语义与新增一致）。
 */
@Data
@Schema(description = "告警规则更新入参")
public class AlertRuleUpdateDTO {

    @NotBlank(message = "规则名称不能为空")
    @Schema(description = "规则名称")
    private String ruleName;

    @NotBlank(message = "监控指标不能为空")
    @Schema(description = "监控指标名")
    private String metricKey;

    @NotBlank(message = "比较操作符不能为空")
    @Schema(description = "比较操作符：> >= < <=")
    private String operator;

    @NotNull(message = "阈值不能为空")
    @Schema(description = "阈值")
    private BigDecimal threshold;

    @NotNull(message = "级别不能为空")
    @Schema(description = "告警级别：1=警告 2=严重")
    private Integer level;

    @Schema(description = "规则开关：1=启用 0=禁用")
    private Integer enabled;

    @Schema(description = "备注")
    private String remark;
}