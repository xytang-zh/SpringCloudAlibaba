package com.xytang.system.monitor.evaluator;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xytang.system.monitor.entity.MonitorAlert;
import com.xytang.system.monitor.entity.MonitorAlertRule;
import com.xytang.system.monitor.entity.MonitorMetric;
import com.xytang.system.monitor.mapper.MonitorAlertMapper;
import com.xytang.system.monitor.mapper.MonitorAlertRuleMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 告警评估器：按启用规则比对采样指标，超阈值产生告警（active），回落恢复（recovered）。
 *
 * <p>同一规则对同一节点只保留一条 active 告警（去重），恢复后闭环。规则在
 * {@code monitor_alert_rule} 表维护，指标键（metric_key）与 {@code monitor_metric} 对齐。</p>
 */
@Slf4j
@Component
public class AlertEvaluator {

    /** 告警状态：告警中 */
    private static final int STATUS_ACTIVE = 1;
    /** 告警状态：已恢复 */
    private static final int STATUS_RECOVERED = 2;
    /** 规则启用值 */
    private static final int ENABLED = 1;
    /** 查询最多返回一条的 SQL 后缀 */
    private static final String LAST_LIMIT_ONE = "LIMIT 1";

    /** 告警规则 Mapper */
    private final MonitorAlertRuleMapper ruleMapper;
    /** 告警记录 Mapper */
    private final MonitorAlertMapper alertMapper;

    /**
     * 构造注入。
     *
     * @param ruleMapper  告警规则 Mapper
     * @param alertMapper 告警记录 Mapper
     */
    public AlertEvaluator(MonitorAlertRuleMapper ruleMapper, MonitorAlertMapper alertMapper) {
        this.ruleMapper = ruleMapper;
        this.alertMapper = alertMapper;
    }

    /**
     * 对一批采样指标执行告警评估。
     *
     * @param metrics 本次采样的指标列表（含 node_key / metric_key / value）
     * @param now     评估时间
     * @return 本次新产生的 active 告警（供推送/日志）
     */
    public List<MonitorAlert> evaluate(List<MonitorMetric> metrics, LocalDateTime now) {
        List<MonitorAlert> created = new ArrayList<>();
        List<MonitorAlertRule> rules = ruleMapper.selectList(
            new LambdaQueryWrapper<MonitorAlertRule>().eq(MonitorAlertRule::getEnabled, ENABLED));
        if (rules.isEmpty()) {
            return created;
        }
        for (MonitorMetric metric : metrics) {
            for (MonitorAlertRule rule : rules) {
                if (!rule.getMetricKey().equals(metric.getMetricKey())) {
                    continue;
                }
                boolean breached = compare(metric.getMetricValue(), rule.getOperator(), rule.getThreshold());
                if (breached) {
                    created.addAll(trigger(rule, metric, now));
                } else {
                    recover(rule, metric.getNodeKey(), now);
                }
            }
        }
        return created;
    }

    /**
     * 触发告警：同规则同节点无 active 告警才插入新告警。
     *
     * @param rule   规则
     * @param metric 超阈值指标
     * @param now    触发时间
     * @return 新插入的告警（已存在 active 时返回空列表）
     */
    private List<MonitorAlert> trigger(MonitorAlertRule rule, MonitorMetric metric, LocalDateTime now) {
        MonitorAlert existing = findActive(rule.getId(), metric.getNodeKey());
        if (existing != null) {
            return List.of();
        }
        MonitorAlert alert = new MonitorAlert();
        alert.setRuleId(rule.getId());
        alert.setRuleName(rule.getRuleName());
        alert.setMetricKey(metric.getMetricKey());
        alert.setNodeKey(metric.getNodeKey());
        alert.setMetricValue(metric.getMetricValue());
        alert.setThreshold(rule.getThreshold());
        alert.setLevel(rule.getLevel());
        alert.setStatus(STATUS_ACTIVE);
        alert.setAlertTime(now);
        alertMapper.insert(alert);
        log.warn("监控告警触发: 规则[{}] 节点[{}] 指标[{}] 当前值 {} 阈值 {}",
                rule.getRuleName(), metric.getNodeKey(), metric.getMetricKey(),
                metric.getMetricValue(), rule.getThreshold());
        return List.of(alert);
    }

    /**
     * 恢复告警：同规则同节点存在 active 告警则置为 recovered。
     *
     * @param rule    规则
     * @param nodeKey 节点标识
     * @param now     恢复时间
     */
    private void recover(MonitorAlertRule rule, String nodeKey, LocalDateTime now) {
        MonitorAlert active = findActive(rule.getId(), nodeKey);
        if (active == null) {
            return;
        }
        active.setStatus(STATUS_RECOVERED);
        active.setRecoverTime(now);
        alertMapper.updateById(active);
        log.info("监控告警恢复: 规则[{}] 节点[{}] 指标[{}]", rule.getRuleName(), nodeKey, rule.getMetricKey());
    }

    /**
     * 按规则 + 节点查询 active 告警。
     *
     * @param ruleId  规则 ID
     * @param nodeKey 节点标识
     * @return active 告警（无则 null）
     */
    private MonitorAlert findActive(Long ruleId, String nodeKey) {
        return alertMapper.selectOne(
            new LambdaQueryWrapper<MonitorAlert>()
                .eq(MonitorAlert::getRuleId, ruleId)
                .eq(MonitorAlert::getNodeKey, nodeKey)
                .eq(MonitorAlert::getStatus, STATUS_ACTIVE)
                .last(LAST_LIMIT_ONE));
    }

    /**
     * 数值比较：按操作符比较当前值与阈值。
     *
     * @param value    当前值
     * @param operator 操作符（> >= < <=）
     * @param threshold 阈值
     * @return 是否命中（超阈值）
     */
    private boolean compare(BigDecimal value, String operator, BigDecimal threshold) {
        int cmp = value.compareTo(threshold);
        return switch (operator) {
            case ">" -> cmp > 0;
            case ">=" -> cmp >= 0;
            case "<" -> cmp < 0;
            case "<=" -> cmp <= 0;
            default -> false;
        };
    }
}