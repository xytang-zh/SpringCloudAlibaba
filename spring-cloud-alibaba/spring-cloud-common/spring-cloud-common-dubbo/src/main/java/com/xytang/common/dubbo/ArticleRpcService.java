package com.xytang.common.dubbo;

/**
 * 文章服务 RPC 契约：供 comment 等服务校验文章存在、查询文章作者。
 */
public interface ArticleRpcService {

    /**
     * 校验文章是否存在（未软删除）。
     *
     * @param articleId 文章 ID
     * @return true=存在，false=不存在
     */
    boolean existsById(Long articleId);

    /**
     * 查询文章作者 ID（供评论通知定位文章作者）。
     *
     * @param articleId 文章 ID
     * @return 作者 ID；文章不存在返回 null
     */
    Long findAuthorId(Long articleId);
}