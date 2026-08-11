package com.xytang.system.monitor.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 告警记录 VO（GET /alerts 返回）。
 *
 * <p>ID 字段类型 Long，经 common-web JacksonConfig 序列化为 String，前端用 string 接收。</p>
 */
@Data
@Schema(description = "告警记录")
public class AlertVO {

    @Schema(description = "告警 ID（雪花 ID，前端 string 接收）")
    private Long id;

    @Schema(description = "触发规则的 ID")
    private Long ruleId;

    @Schema(description = "规则名称")
    private String ruleName;

    @Schema(description = "指标名")
    private String metricKey;

    @Schema(description = "触发节点标识")
    private String nodeKey;

    @Schema(description = "触发时的指标值")
    private BigDecimal metricValue;

    @Schema(description = "规则的阈值")
    private BigDecimal threshold;

    @Schema(description = "告警级别：1=警告 2=严重")
    private Integer level;

    @Schema(description = "状态（字符码：ACTIVE=告警中 RECOVERED=已恢复）")
    private String status;

    @Schema(description = "状态文本（如：告警中/已恢复）")
    private String statusText;

    @Schema(description = "告警触发时间")
    private LocalDateTime alertTime;

    @Schema(description = "恢复时间（未恢复为 null）")
    private LocalDateTime recoverTime;
}