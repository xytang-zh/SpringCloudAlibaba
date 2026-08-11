package com.xytang.system.service;

import com.xytang.system.vo.StatsSummaryVO;

/**
 * 数据统计服务：聚合用户/在线/文章维度指标，供管理统计面板使用。
 */
public interface StatsService {

    /**
     * 查询统计汇总。
     *
     * @param range 统计周期：today=当天、7d=近 7 天、30d=近 30 天
     * @return 统计汇总 VO（用户数/在线数/新增文章数）
     * @throws com.xytang.common.core.exception.BusinessException range 非法时抛出
     */
    StatsSummaryVO summary(String range);
}