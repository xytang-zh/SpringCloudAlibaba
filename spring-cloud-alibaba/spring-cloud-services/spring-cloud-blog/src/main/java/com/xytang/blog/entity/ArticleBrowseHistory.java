package com.xytang.blog.entity;

import lombok.Data;
import org.springframework.data.mongodb.core.mapping.Document;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 文章浏览历史文档（spring-cloud-blog.blog_article_browse_history）。
 *
 * <p>字段对齐 {@code script/sql/mongodb/01-init-collections.js} 的 blog_article_browse_history 契约：
 * 唯一索引 (userId, articleId, browseDate) 保证同日去重——同一天重复浏览命中索引更新 browseTime，
 * 跨天浏览因 browseDate 不同生成新记录。写入用 upsert（见 {@link com.xytang.blog.entity.BrowseHistoryService}）。</p>
 */
@Data
@Document(collection = "blog_article_browse_history")
public class ArticleBrowseHistory implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 浏览用户 ID */
    private Long userId;

    /** 文章 ID */
    private Long articleId;

    /** 文章标题（记录时冗余，避免列表查询二次回表） */
    private String articleTitle;

    /** 文章作者 ID */
    private Long authorId;

    /** 浏览日期（yyyy-MM-dd，同日去重键） */
    private String browseDate;

    /** 最近浏览时间（同日重复浏览时更新为最新） */
    private LocalDateTime browseTime;

    /** 首次浏览时间（upsert 首次插入时写入） */
    private LocalDateTime createTime;
}