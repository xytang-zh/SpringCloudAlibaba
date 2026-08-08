package com.xytang.article.service;

import com.xytang.article.browsehistory.ArticleBrowseHistory;
import com.xytang.common.core.response.PageResult;

/**
 * 浏览历史服务：记录（同日去重 upsert）+ 分页查询（90 天内倒序）。
 */
public interface BrowseHistoryService {

    /**
     * 记录一次浏览：同一天同一篇文章去重合并（更新浏览时间），跨天生成新记录。
     * <p>文章不存在或参数为空时静默忽略，不抛异常（不影响浏览行为）。</p>
     *
     * @param userId    浏览用户 ID
     * @param articleId 文章 ID
     */
    void record(Long userId, Long articleId);

    /**
     * 分页查询某用户浏览历史（仅最近 90 天，按浏览时间倒序）。
     *
     * @param userId 用户 ID
     * @param page   页码
     * @param size   每页条数
     * @return 浏览历史分页结果
     */
    PageResult<ArticleBrowseHistory> page(Long userId, int page, int size);
}