package com.xytang.system.monitor.service;

import com.xytang.common.core.response.PageResult;
import com.xytang.system.enums.AlertStatus;
import com.xytang.system.monitor.dto.AlertRuleCreateDTO;
import com.xytang.system.monitor.dto.AlertRuleUpdateDTO;
import com.xytang.system.monitor.vo.AlertRuleVO;
import com.xytang.system.monitor.vo.AlertVO;
import com.xytang.system.monitor.vo.MetricPointVO;
import com.xytang.system.monitor.vo.MonitorSnapshotVO;

import java.util.List;

/**
 * 服务器监控服务：采集编排、历史曲线、告警查询与规则管理。
 */
public interface MonitorService {

    /**
     * 采集一次主机+应用指标并组装实时快照（不落库，供 GET /servers）。
     *
     * @return 实时快照
     */
    MonitorSnapshotVO snapshot();

    /**
     * 采样编排（MonitorSampler 每 10s 调用）：采集 → 落库 monitor_metric → 告警评估 → WebSocket 推送。
     */
    void collectAndStore();

    /**
     * 历史曲线查询：按时间范围降采样返回指标序列。
     *
     * @param range     范围：1h / 24h / 7d
     * @param metricKey 指标名
     * @param nodeKey   节点标识（可空，空则查全部节点）
     * @return 降采样后的数据点列表
     */
    List<MetricPointVO> queryMetrics(String range, String metricKey, String nodeKey);

    /**
     * 告警分页查询。
     *
     * @param page   页码（从 1 开始）
     * @param size   每页条数
     * @param status 状态过滤（可空：1=告警中 2=已恢复）
     * @return 告警分页结果
     */
    PageResult<AlertVO> pageAlerts(int page, int size, AlertStatus status);

    /**
     * 告警规则列表。
     *
     * @return 规则列表
     */
    List<AlertRuleVO> listAlertRules();

    /**
     * 新增告警规则。
     *
     * @param dto 新增入参
     * @return 新规则 ID
     */
    Long createAlertRule(AlertRuleCreateDTO dto);

    /**
     * 更新告警规则（PUT 全量更新）。
     *
     * @param id  规则 ID
     * @param dto 更新入参
     */
    void updateAlertRule(Long id, AlertRuleUpdateDTO dto);

    /**
     * 删除告警规则。
     *
     * @param id 规则 ID
     */
    void deleteAlertRule(Long id);

    /**
     * 清理超过保留天数的历史指标（每日凌晨执行）。
     */
    void cleanupExpired();
}