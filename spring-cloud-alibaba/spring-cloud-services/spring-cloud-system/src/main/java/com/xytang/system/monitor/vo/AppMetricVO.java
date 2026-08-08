package com.xytang.system.monitor.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 应用层指标 VO（拉取各服务 /actuator/prometheus 解析）。
 */
@Data
@Schema(description = "微服务应用指标")
public class AppMetricVO {

    @Schema(description = "服务名（spring.application.name）")
    private String serviceName;

    @Schema(description = "实例标识（{ip}:{port}）")
    private String instanceId;

    @Schema(description = "实例状态：UP=正常 DOWN=离线/异常")
    private String status;

    @Schema(description = "JVM 堆内存已用（字节）")
    private long jvmHeapUsedBytes;

    @Schema(description = "JVM 堆内存最大（字节）")
    private long jvmHeapMaxBytes;

    @Schema(description = "JVM GC 次数（累计）")
    private long jvmGcCount;

    @Schema(description = "JVM 存活线程数")
    private int threadCount;

    @Schema(description = "HTTP 请求总数（累计）")
    private long httpRequestsTotal;
}