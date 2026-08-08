package com.xytang.system.monitor.collector;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prometheus 文本格式（text/plain，version 0.0.4）轻量解析器。
 *
 * <p>只提取监控台关心的关键指标并按需聚合（堆内存已用/最大、GC 次数、存活线程、HTTP 请求累计），
 * 不引入完整 Prometheus 客户端库。行格式：{@code metric_name{label="value"} value}。</p>
 */
public final class PrometheusTextParser {

    /** 指标行正则：metric 名（可选带 labels）+ 数值 */
    private static final Pattern METRIC_LINE =
            Pattern.compile("^([a-zA-Z_:][a-zA-Z0-9_:]*)(?:\\{([^}]*)})?\\s+(-?[0-9.eE+]+)\\s*$");

    /** 正则捕获组：数值（每组 1=指标名 2=labels 3=数值） */
    private static final int GROUP_VALUE = 3;

    private PrometheusTextParser() {
        // 工具类禁止实例化
    }

    /**
     * 解析 Prometheus 文本并聚合关键指标。
     *
     * @param text {code}/actuator/prometheus{code} 返回的文本
     * @return 聚合结果（无匹配项时字段为 0）
     */
    public static PromMetrics parse(String text) {
        PromMetrics metrics = new PromMetrics();
        if (text == null || text.isBlank()) {
            return metrics;
        }
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            Matcher matcher = METRIC_LINE.matcher(trimmed);
            if (!matcher.matches()) {
                continue;
            }
            String name = matcher.group(1);
            String labels = matcher.group(2) == null ? "" : matcher.group(2);
            double value = Double.parseDouble(matcher.group(GROUP_VALUE));
            // 堆内存指标只统计 area="heap" 的样本
            switch (name) {
                case "jvm_memory_used_bytes" -> {
                    if (labels.contains("area=\"heap\"")) {
                        metrics.heapUsed += value;
                    }
                }
                case "jvm_memory_max_bytes" -> {
                    if (labels.contains("area=\"heap\"")) {
                        metrics.heapMax += value;
                    }
                }
                case "jvm_gc_pause_seconds_count", "jvm_gc_collection_seconds_count" -> {
                    metrics.gcCount += value;
                }
                case "jvm_threads_live_threads" -> metrics.threadCount = (int) value;
                case "http_server_requests_seconds_count" -> metrics.httpRequests += value;
                default -> {
                    // 无关指标忽略
                }
            }
        }
        return metrics;
    }

    /**
     * 解析结果聚合体。
     */
    public static final class PromMetrics {
        /** JVM 堆内存已用（字节） */
        private double heapUsed;
        /** JVM 堆内存最大值（字节） */
        private double heapMax;
        /** JVM GC 次数（累计） */
        private double gcCount;
        /** JVM 存活线程数 */
        private int threadCount;
        /** HTTP 请求总数（累计） */
        private double httpRequests;

        public double getHeapUsed() {
            return heapUsed;
        }

        public double getHeapMax() {
            return heapMax;
        }

        public double getGcCount() {
            return gcCount;
        }

        public int getThreadCount() {
            return threadCount;
        }

        public double getHttpRequests() {
            return httpRequests;
        }
    }
}