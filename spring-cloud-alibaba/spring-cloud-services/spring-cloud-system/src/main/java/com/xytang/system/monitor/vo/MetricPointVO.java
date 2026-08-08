package com.xytang.system.monitor.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 历史曲线点 VO（GET /metrics 返回）。
 */
@Data
@Schema(description = "历史曲线数据点")
public class MetricPointVO {

    @Schema(description = "采样/聚合时间")
    private LocalDateTime time;

    @Schema(description = "指标值（降采样后为桶内均值）")
    private BigDecimal value;
}