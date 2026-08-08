package com.xytang.system.monitor.sampler;

import com.xytang.system.monitor.service.MonitorService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 监控采样调度器。
 *
 * <p>两个定时任务：每 10s 采样一次（周期可配 {@code monitor.sample.interval-ms}）、
 * 每日凌晨 1:30 清理超过保留天数的历史指标。异常仅记录日志，不中断后续调度。</p>
 */
@Slf4j
@Component
public class MonitorSampler {

    /** 监控服务（采集编排 + 清理） */
    private final MonitorService monitorService;

    /**
     * 构造注入。
     *
     * @param monitorService 监控服务
     */
    public MonitorSampler(MonitorService monitorService) {
        this.monitorService = monitorService;
    }

    /**
     * 定时采样：采集 → 落库 → 告警评估 → WebSocket 推送。
     */
    @Scheduled(fixedDelayString = "${monitor.sample.interval-ms:10000}")
    public void sample() {
        try {
            monitorService.collectAndStore();
        } catch (RuntimeException e) {
            log.error("监控采样异常: {}", e.getMessage(), e);
        }
    }

    /**
     * 每日清理过期历史指标（保留天数 {@code monitor.history.retention-days}）。
     */
    @Scheduled(cron = "0 30 1 * * ?")
    public void cleanupExpired() {
        try {
            monitorService.cleanupExpired();
        } catch (RuntimeException e) {
            log.error("监控指标清理异常: {}", e.getMessage(), e);
        }
    }
}