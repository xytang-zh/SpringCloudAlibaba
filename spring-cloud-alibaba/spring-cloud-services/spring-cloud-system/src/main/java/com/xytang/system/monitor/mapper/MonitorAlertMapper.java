package com.xytang.system.monitor.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.system.monitor.entity.MonitorAlert;

/**
 * 监控告警记录 Mapper。
 *
 * <p>告警列表分页、按状态（active/recovered）过滤在 Service 层用
 * LambdaQueryWrapper 完成。</p>
 */
public interface MonitorAlertMapper extends BaseMapper<MonitorAlert> {
}