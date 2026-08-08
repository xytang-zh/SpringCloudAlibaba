package com.xytang.system.monitor.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.system.monitor.entity.MonitorMetric;

/**
 * 监控指标时序 Mapper。
 *
 * <p>历史曲线查询（按 metric_key + node_key + 时间范围）在 Service 层用
 * LambdaQueryWrapper 完成，此处仅声明基础 CRUD。</p>
 */
public interface MonitorMetricMapper extends BaseMapper<MonitorMetric> {
}