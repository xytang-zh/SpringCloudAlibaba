package com.xytang.system.monitor.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.toolkit.Db;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xytang.common.core.response.PageResult;
import com.xytang.system.enums.AlertStatus;
import com.xytang.system.monitor.collector.AppMetricsCollector;
import com.xytang.system.monitor.collector.HostMetricsCollector;
import com.xytang.system.monitor.config.MonitorProperties;
import com.xytang.system.monitor.dto.AlertRuleCreateDTO;
import com.xytang.system.monitor.dto.AlertRuleUpdateDTO;
import com.xytang.system.monitor.entity.MonitorAlert;
import com.xytang.system.monitor.entity.MonitorAlertRule;
import com.xytang.system.monitor.entity.MonitorMetric;
import com.xytang.system.monitor.evaluator.AlertEvaluator;
import com.xytang.system.monitor.mapper.MonitorAlertMapper;
import com.xytang.system.monitor.mapper.MonitorAlertRuleMapper;
import com.xytang.system.monitor.mapper.MonitorMetricMapper;
import com.xytang.system.monitor.service.MonitorService;
import com.xytang.system.monitor.vo.AlertRuleVO;
import com.xytang.system.monitor.vo.AlertVO;
import com.xytang.system.monitor.vo.AppMetricVO;
import com.xytang.system.monitor.vo.HostMetricVO;
import com.xytang.system.monitor.vo.MetricPointVO;
import com.xytang.system.monitor.vo.MonitorSnapshotVO;
import com.xytang.system.monitor.ws.MonitorWebSocketHandler;
import com.fasterxml.jackson.core.JsonProcessingException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务器监控服务实现。
 *
 * <p>核心编排在 {@link #collectAndStore()}：OSHI 采主机 + Nacos 发现拉应用 →
 * 批量落库 monitor_metric → AlertEvaluator 告警评估 → WebSocket 广播快照。</p>
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class MonitorServiceImpl implements MonitorService {

    /** 主机节点类型 */
    private static final String NODE_TYPE_HOST = "host";
    /** 应用节点类型 */
    private static final String NODE_TYPE_APP = "app";
    /** 主机节点 key（monitor_metric.node_key） */
    private static final String NODE_KEY_HOST = "host";
    /** 规则启用值 */
    private static final int ENABLED = 1;
    /** 1h 范围不再聚合，直接返回原始样本 */
    private static final long BUCKET_RAW = 10;
    /** 24h 范围起始时间偏移（小时） */
    private static final int HOURS_24 = 24;
    /** 7d 范围起始时间偏移（天） */
    private static final int DAYS_7 = 7;
    /** 24h 范围降采样时间桶（秒） */
    private static final long BUCKET_24H = 300;
    /** 7d 范围降采样时间桶（秒） */
    private static final long BUCKET_7D = 1800;

    private final HostMetricsCollector hostMetricsCollector;
    private final AppMetricsCollector appMetricsCollector;
    private final MonitorMetricMapper monitorMetricMapper;
    private final MonitorAlertMapper monitorAlertMapper;
    private final MonitorAlertRuleMapper monitorAlertRuleMapper;
    private final AlertEvaluator alertEvaluator;
    private final MonitorWebSocketHandler webSocketHandler;
    private final MonitorProperties properties;
    private final ObjectMapper objectMapper;

    @Override
    public MonitorSnapshotVO snapshot() {
        LocalDateTime now = LocalDateTime.now();
        return buildSnapshot(hostMetricsCollector.collect(), appMetricsCollector.collect(), now);
    }

    /**
     * 采样编排：采集 → 落库 → 告警 → 推送（同一事务，告警与落库原子）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void collectAndStore() {
        LocalDateTime now = LocalDateTime.now();
        HostMetricVO host = hostMetricsCollector.collect();
        List<AppMetricVO> apps = appMetricsCollector.collect();

        List<MonitorMetric> metrics = new ArrayList<>();
        collectHostMetrics(metrics, host, now);
        collectAppMetrics(metrics, apps, now);
        if (!metrics.isEmpty()) {
            Db.saveBatch(metrics);
        }

        alertEvaluator.evaluate(metrics, now);

        pushSnapshot(buildSnapshot(host, apps, now));
    }

    @Override
    public List<MetricPointVO> queryMetrics(String range, String metricKey, String nodeKey) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime start = rangeStart(range, now);
        boolean hasNode = StringUtils.hasText(nodeKey);
        List<MonitorMetric> rows = monitorMetricMapper.selectList(
            new LambdaQueryWrapper<MonitorMetric>()
                .eq(MonitorMetric::getMetricKey, metricKey)
                .eq(hasNode, MonitorMetric::getNodeKey, nodeKey)
                .ge(MonitorMetric::getSampleTime, start)
                .orderByAsc(MonitorMetric::getSampleTime));
        return downsample(rows, bucketSecondsFor(range));
    }

    @Override
    public PageResult<AlertVO> pageAlerts(int page, int size, AlertStatus status) {
        Page<MonitorAlert> p = new Page<>(page, size);
        LambdaQueryWrapper<MonitorAlert> wrapper = new LambdaQueryWrapper<MonitorAlert>()
                .eq(status != null, MonitorAlert::getStatus, status)
                .orderByDesc(MonitorAlert::getAlertTime);
        Page<MonitorAlert> result = monitorAlertMapper.selectPage(p, wrapper);
        List<AlertVO> vos = result.getRecords().stream().map(this::toAlertVO).toList();
        return PageResult.of(vos, result.getTotal(), page, size);
    }

    @Override
    public List<AlertRuleVO> listAlertRules() {
        return monitorAlertRuleMapper.selectList(
                new LambdaQueryWrapper<MonitorAlertRule>().orderByAsc(MonitorAlertRule::getMetricKey))
            .stream().map(this::toAlertRuleVO).toList();
    }

    @Override
    public Long createAlertRule(AlertRuleCreateDTO dto) {
        MonitorAlertRule rule = new MonitorAlertRule();
        rule.setRuleName(dto.getRuleName());
        rule.setMetricKey(dto.getMetricKey());
        rule.setOperator(dto.getOperator());
        rule.setThreshold(dto.getThreshold());
        rule.setLevel(dto.getLevel());
        rule.setEnabled(dto.getEnabled() == null ? ENABLED : dto.getEnabled());
        rule.setRemark(dto.getRemark());
        monitorAlertRuleMapper.insert(rule);
        return rule.getId();
    }

    @Override
    public void updateAlertRule(Long id, AlertRuleUpdateDTO dto) {
        MonitorAlertRule rule = new MonitorAlertRule();
        rule.setId(id);
        rule.setRuleName(dto.getRuleName());
        rule.setMetricKey(dto.getMetricKey());
        rule.setOperator(dto.getOperator());
        rule.setThreshold(dto.getThreshold());
        rule.setLevel(dto.getLevel());
        rule.setEnabled(dto.getEnabled() == null ? ENABLED : dto.getEnabled());
        rule.setRemark(dto.getRemark());
        monitorAlertRuleMapper.updateById(rule);
    }

    @Override
    public void deleteAlertRule(Long id) {
        monitorAlertRuleMapper.deleteById(id);
    }

    @Override
    public void cleanupExpired() {
        LocalDateTime deadline = LocalDateTime.now().minusDays(properties.getHistory().getRetentionDays());
        int deleted = monitorMetricMapper.delete(
            new LambdaQueryWrapper<MonitorMetric>().lt(MonitorMetric::getSampleTime, deadline));
        if (deleted > 0) {
            log.info("清理过期监控指标 {} 条（早于 {}）", deleted, deadline);
        }
    }

    /**
     * 组装主机指标落库样本。
     *
     * @param metrics 目标列表
     * @param host    主机指标
     * @param now     采样时间
     */
    private void collectHostMetrics(List<MonitorMetric> metrics, HostMetricVO host, LocalDateTime now) {
        addMetric(metrics, NODE_TYPE_HOST, NODE_KEY_HOST, "cpu_usage", host.getCpuUsage(), now);
        addMetric(metrics, NODE_TYPE_HOST, NODE_KEY_HOST, "memory_usage", host.getMemoryUsage(), now);
        addMetric(metrics, NODE_TYPE_HOST, NODE_KEY_HOST, "disk_usage", host.getDiskUsage(), now);
        addMetric(metrics, NODE_TYPE_HOST, NODE_KEY_HOST, "network_in", host.getNetworkIn(), now);
        addMetric(metrics, NODE_TYPE_HOST, NODE_KEY_HOST, "network_out", host.getNetworkOut(), now);
        addMetric(metrics, NODE_TYPE_HOST, NODE_KEY_HOST, "thread_count", host.getThreadCount(), now);
    }

    /**
     * 组装各服务实例指标落库样本（仅 UP 且堆内存已用 > 0 的实例落指标）。
     *
     * @param metrics 目标列表
     * @param apps    应用指标列表
     * @param now     采样时间
     */
    private void collectAppMetrics(List<MonitorMetric> metrics, List<AppMetricVO> apps, LocalDateTime now) {
        for (AppMetricVO app : apps) {
            if (!"UP".equals(app.getStatus()) || app.getJvmHeapUsedBytes() <= 0) {
                continue;
            }
            String nodeKey = app.getServiceName() + ":" + app.getInstanceId();
            addMetric(metrics, NODE_TYPE_APP, nodeKey, "jvm_heap_used_bytes", app.getJvmHeapUsedBytes(), now);
            addMetric(metrics, NODE_TYPE_APP, nodeKey, "jvm_gc_count", app.getJvmGcCount(), now);
            addMetric(metrics, NODE_TYPE_APP, nodeKey, "thread_count", app.getThreadCount(), now);
            addMetric(metrics, NODE_TYPE_APP, nodeKey, "http_requests_total", app.getHttpRequestsTotal(), now);
        }
    }

    /**
     * 构造指标落库样本。
     *
     * @param metrics   目标列表
     * @param nodeType  节点类型（host/app）
     * @param nodeKey   节点标识
     * @param metricKey 指标名
     * @param value     指标值
     * @param now       采样时间
     */
    private void addMetric(List<MonitorMetric> metrics, String nodeType, String nodeKey,
                           String metricKey, double value, LocalDateTime now) {
        MonitorMetric metric = new MonitorMetric();
        metric.setNodeType(nodeType);
        metric.setNodeKey(nodeKey);
        metric.setMetricKey(metricKey);
        metric.setMetricValue(BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP));
        metric.setSampleTime(now);
        metrics.add(metric);
    }

    /**
     * 组装实时快照 VO。
     *
     * @param host 主机指标
     * @param apps 应用指标
     * @param now  采集时间
     * @return 快照 VO
     */
    private MonitorSnapshotVO buildSnapshot(HostMetricVO host, List<AppMetricVO> apps, LocalDateTime now) {
        MonitorSnapshotVO snapshot = new MonitorSnapshotVO();
        snapshot.setCollectTime(now);
        snapshot.setHost(host);
        snapshot.setApps(apps);
        return snapshot;
    }

    /**
     * 序列化快照并广播给已连接前端。
     *
     * @param snapshot 快照 VO
     */
    private void pushSnapshot(MonitorSnapshotVO snapshot) {
        try {
            webSocketHandler.broadcast(objectMapper.writeValueAsString(snapshot));
        } catch (JsonProcessingException e) {
            log.warn("序列化并推送监控快照失败: {}", e.getMessage());
        }
    }

    /**
     * 计算历史查询起始时间。
     *
     * @param range 范围标识（1h/24h/7d）
     * @param now   当前时间
     * @return 起始时间
     */
    private LocalDateTime rangeStart(String range, LocalDateTime now) {
        return switch (range == null ? "" : range) {
            case "24h" -> now.minusHours(HOURS_24);
            case "7d" -> now.minusDays(DAYS_7);
            default -> now.minusHours(1);
        };
    }

    /**
     * 按范围返回降采样时间桶（秒）。
     *
     * @param range 范围标识
     * @return 桶宽（秒），1h 返回 10 表示不聚合
     */
    private long bucketSecondsFor(String range) {
        return switch (range == null ? "" : range) {
            case "24h" -> BUCKET_24H;
            case "7d" -> BUCKET_7D;
            default -> BUCKET_RAW;
        };
    }

    /**
     * 降采样：按时间桶聚合求均值（保持时间戳递增）。
     *
     * @param rows          原始样本（按时间升序）
     * @param bucketSeconds 桶宽（秒），小于等于 10 时直接返回原始点
     * @return 降采样后的数据点
     */
    private List<MetricPointVO> downsample(List<MonitorMetric> rows, long bucketSeconds) {
        if (rows.isEmpty()) {
            return List.of();
        }
        if (bucketSeconds <= BUCKET_RAW) {
            return rows.stream().map(this::toPoint).toList();
        }
        ZoneId zone = ZoneId.systemDefault();
        Map<Long, List<BigDecimal>> buckets = new LinkedHashMap<>();
        for (MonitorMetric row : rows) {
            long bucket = row.getSampleTime().atZone(zone).toEpochSecond() / bucketSeconds;
            buckets.computeIfAbsent(bucket, k -> new ArrayList<>()).add(row.getMetricValue());
        }
        List<MetricPointVO> points = new ArrayList<>();
        for (Map.Entry<Long, List<BigDecimal>> entry : buckets.entrySet()) {
            BigDecimal sum = entry.getValue().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal avg = sum.divide(BigDecimal.valueOf(entry.getValue().size()), 2, RoundingMode.HALF_UP);
            MetricPointVO point = new MetricPointVO();
            point.setTime(LocalDateTime.ofInstant(Instant.ofEpochSecond(entry.getKey() * bucketSeconds), zone));
            point.setValue(avg);
            points.add(point);
        }
        return points;
    }

    /**
     * 样本转数据点。
     *
     * @param row 样本
     * @return 数据点
     */
    private MetricPointVO toPoint(MonitorMetric row) {
        MetricPointVO point = new MetricPointVO();
        point.setTime(row.getSampleTime());
        point.setValue(row.getMetricValue());
        return point;
    }

    /**
     * 告警实体转 VO。
     *
     * @param alert 告警实体
     * @return 告警 VO
     */
    private AlertVO toAlertVO(MonitorAlert alert) {
        AlertVO vo = new AlertVO();
        vo.setId(alert.getId());
        vo.setRuleId(alert.getRuleId());
        vo.setRuleName(alert.getRuleName());
        vo.setMetricKey(alert.getMetricKey());
        vo.setNodeKey(alert.getNodeKey());
        vo.setMetricValue(alert.getMetricValue());
        vo.setThreshold(alert.getThreshold());
        vo.setLevel(alert.getLevel());
        vo.setStatus(alert.getStatus().getCode());
        vo.setStatusText(alert.getStatus().getDesc());
        vo.setAlertTime(alert.getAlertTime());
        vo.setRecoverTime(alert.getRecoverTime());
        return vo;
    }

    /**
     * 规则实体转 VO。
     *
     * @param rule 规则实体
     * @return 规则 VO
     */
    private AlertRuleVO toAlertRuleVO(MonitorAlertRule rule) {
        AlertRuleVO vo = new AlertRuleVO();
        vo.setId(rule.getId());
        vo.setRuleName(rule.getRuleName());
        vo.setMetricKey(rule.getMetricKey());
        vo.setOperator(rule.getOperator());
        vo.setThreshold(rule.getThreshold());
        vo.setLevel(rule.getLevel());
        vo.setEnabled(rule.getEnabled());
        vo.setRemark(rule.getRemark());
        vo.setUpdateTime(rule.getUpdateTime());
        return vo;
    }
}