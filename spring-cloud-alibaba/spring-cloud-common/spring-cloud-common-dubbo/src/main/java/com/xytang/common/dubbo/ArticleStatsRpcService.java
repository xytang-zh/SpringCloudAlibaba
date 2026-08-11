package com.xytang.common.dubbo;

import java.time.LocalDateTime;

/**
 * 文章统计 RPC 契约：供 system（数据统计）经 Dubbo 调 blog 获取文章维度指标。
 *
 * <p>文章数据（t_article）在 blog 服务，system 的统计汇总接口经本接口跨服务读取新增文章数，
 * 避免直接连 blog 库（专库专用）；实现类放 blog 服务 {@code rpc} 包，用 {@code @DubboService} 暴露。</p>
 */
public interface ArticleStatsRpcService {

    /**
     * 统计发布（含所有非草稿状态）且未删除的文章数量。
     *
     * <p>用于数据统计面板的"新增文章数"：按发布时间大于等于起始时间计新增，
     * 排除已删除记录；起始时间为 null 时返回全部存量计数。</p>
     *
     * @param start 起始时间（含，可为 null 表示不过滤）
     * @return 满足条件的文章数
     */
    long countArticlesSince(LocalDateTime start);
}