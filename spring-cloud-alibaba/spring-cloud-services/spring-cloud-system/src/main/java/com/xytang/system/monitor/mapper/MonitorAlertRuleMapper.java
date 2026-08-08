package com.xytang.system.monitor.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.system.monitor.entity.MonitorAlertRule;

/**
 * 监控告警规则 Mapper。
 *
 * <p>告警评估时读取所有启用规则（enabled=1），规则 CRUD 在 Service 层完成。</p>
 */
public interface MonitorAlertRuleMapper extends BaseMapper<MonitorAlertRule> {
}