package com.xytang.system.monitor.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * 服务器监控业务配置（读取：application.yml / Nacos 中 {@code monitor.*}）。
 *
 * <p>被 MonitorSampler / AlertEvaluator / 清理任务消费，控制采样周期、保留天数、拉取超时与默认阈值。</p>
 */
@Data
@ConfigurationProperties(prefix = "monitor")
public class MonitorProperties {

    /** 采样周期配置 */
    private Sample sample = new Sample();

    /** 历史保留配置 */
    private History history = new History();

    /** 应用指标拉取配置 */
    private AppMetrics appMetrics = new AppMetrics();

    /** 默认告警阈值配置 */
    private Alert alert = new Alert();

    /** 采样周期：MonitorSampler 的 @Scheduled 固定间隔 */
    @Data
    public static class Sample {
        /** 采样间隔（毫秒），默认 10s */
        private long intervalMs = 10000;
    }

    /** 历史保留：每日清理任务删除超过保留天数的指标 */
    @Data
    public static class History {
        /** 指标保留天数，默认 7 天 */
        private int retentionDays = 7;
    }

    /** 应用指标拉取：AppMetricsCollector 经 WebClient 拉取各服务 /actuator/prometheus */
    @Data
    public static class AppMetrics {
        /** 单实例拉取超时（毫秒），默认 3s */
        private long timeoutMs = 3000;
    }

    /** 默认告警阈值：首次启动未配置规则时兜底，经告警规则接口可调整 */
    @Data
    public static class Alert {
        /** CPU 使用率阈值（%），默认 90 */
        private BigDecimal cpuThreshold = BigDecimal.valueOf(90);

        /** 内存使用率阈值（%），默认 85 */
        private BigDecimal memoryThreshold = BigDecimal.valueOf(85);
    }
}