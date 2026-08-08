package com.xytang.system.monitor.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 主机层指标 VO（OSHI 采集 system 所在本机）。
 */
@Data
@Schema(description = "主机层指标")
public class HostMetricVO {

    @Schema(description = "主机名")
    private String hostName;

    @Schema(description = "CPU 使用率（0-100）")
    private double cpuUsage;

    @Schema(description = "系统负载（1 分钟）")
    private double systemLoad;

    @Schema(description = "CPU 物理核数")
    private int cpuCoreCount;

    @Schema(description = "内存总量（字节）")
    private long memoryTotal;

    @Schema(description = "内存已用（字节）")
    private long memoryUsed;

    @Schema(description = "内存使用率（0-100）")
    private double memoryUsage;

    @Schema(description = "磁盘总量（字节）")
    private long diskTotal;

    @Schema(description = "磁盘已用（字节）")
    private long diskUsed;

    @Schema(description = "磁盘使用率（0-100）")
    private double diskUsage;

    @Schema(description = "网络入流量（字节/秒）")
    private long networkIn;

    @Schema(description = "网络出流量（字节/秒）")
    private long networkOut;

    @Schema(description = "系统线程数")
    private int threadCount;
}