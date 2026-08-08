package com.xytang.system.monitor.collector;

import com.xytang.system.monitor.config.MonitorProperties;
import com.xytang.system.monitor.vo.AppMetricVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 应用层指标采集器：经 Nacos（DiscoveryClient）发现各微服务实例，
 * 用 WebClient 拉取 {@code /actuator/prometheus} 并解析 JVM/HTTP 指标。
 *
 * <p>单实例拉取失败（未启动/超时）标记 status=DOWN，不影响其他实例采集与整体快照。</p>
 */
@Slf4j
@Component
public class AppMetricsCollector {

    /** 服务发现客户端（返回 Nacos 注册的全部服务与实例） */
    private final DiscoveryClient discoveryClient;

    /** 响应式 HTTP 客户端（拉取各实例指标，避免阻塞调度线程） */
    private final WebClient webClient;

    /** 监控配置（拉取超时） */
    private final MonitorProperties properties;

    /**
     * 构造注入。
     *
     * @param discoveryClient    服务发现客户端
     * @param webClientBuilder   WebClient 构建器（Spring Boot 自动配置）
     * @param properties         监控配置
     */
    public AppMetricsCollector(DiscoveryClient discoveryClient,
                               WebClient.Builder webClientBuilder,
                               MonitorProperties properties) {
        this.discoveryClient = discoveryClient;
        this.webClient = webClientBuilder.build();
        this.properties = properties;
    }

    /**
     * 采集全部注册微服务实例的应用指标。
     *
     * @return 应用指标列表（含离线实例，status=DOWN）
     */
    public List<AppMetricVO> collect() {
        List<AppMetricVO> result = new ArrayList<>();
        List<String> services = discoveryClient.getServices();
        for (String service : services) {
            List<ServiceInstance> instances = discoveryClient.getInstances(service);
            for (ServiceInstance instance : instances) {
                result.add(fetchInstance(service, instance));
            }
        }
        return result;
    }

    /**
     * 拉取并解析单个实例的 Prometheus 指标。
     *
     * @param service  服务名
     * @param instance 实例元数据
     * @return 应用指标 VO（失败时 status=DOWN，其余字段为 0）
     */
    private AppMetricVO fetchInstance(String service, ServiceInstance instance) {
        AppMetricVO vo = new AppMetricVO();
        vo.setServiceName(service);
        vo.setInstanceId(instance.getHost() + ":" + instance.getPort());
        vo.setStatus("DOWN");
        try {
            String url = "http://" + instance.getHost() + ":" + instance.getPort() + "/actuator/prometheus";
            String promText = webClient.get()
                        .uri(url)
                        .retrieve()
                        .bodyToMono(String.class)
                        .timeout(Duration.ofMillis(properties.getAppMetrics().getTimeoutMs()))
                        .block();
            PrometheusTextParser.PromMetrics metrics = PrometheusTextParser.parse(promText);
            vo.setStatus("UP");
            vo.setJvmHeapUsedBytes((long) metrics.getHeapUsed());
            vo.setJvmHeapMaxBytes((long) metrics.getHeapMax());
            vo.setJvmGcCount((long) metrics.getGcCount());
            vo.setThreadCount(metrics.getThreadCount());
            vo.setHttpRequestsTotal((long) metrics.getHttpRequests());
        } catch (RuntimeException e) {
            log.warn("拉取服务 {} 实例 {} 指标失败: {}", service, vo.getInstanceId(), e.getMessage());
        }
        return vo;
    }
}