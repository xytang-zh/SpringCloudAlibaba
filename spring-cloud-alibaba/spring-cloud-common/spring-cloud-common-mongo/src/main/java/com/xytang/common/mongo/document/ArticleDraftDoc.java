package com.xytang.common.mongo.document;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 文章草稿箱文档（spring-cloud-blog.blog_article_draft）。
 *
 * <p>字段对齐 {@code script/sql/mongodb/01-init-collections.js} 的 article_draft 契约：
 * 作者、标题、Markdown 原文、分类/标签、自动保存时间、时间戳；
 * {@code authorId + updateTime} 复合索引支撑"我的草稿"列表（作者隔离 + 更新时间倒序）。
 */
@Data
@Document(collection = "blog_article_draft")
@CompoundIndexes({
    @CompoundIndex(name = "idx_author_time", def = "{'authorId': 1, 'updateTime': -1}")
})
public class ArticleDraftDoc implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 草稿主键（雪花 ID 的 String 形式，与文章体系一致，避免前端 Number 精度丢失） */
    @Id
    private String id;

    /** 作者 ID（雪花 ID，Long 无损存储） */
    private Long authorId;

    /** 作者用户名（冗余，便于展示） */
    private String authorName;

    /** 标题 */
    private String title;

    /** Markdown 原文（草稿箱不存渲染 HTML，发布时再渲染） */
    private String contentMd;

    /** 分类 URL 别名 */
    private String categorySlug;

    /** 标签 URL 别名列表 */
    private List<String> tagSlugs;

    /** 自动保存时间 */
    private LocalDateTime autoSaveTime;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间（复合索引，支撑"我的草稿"倒序列表） */
    private LocalDateTime updateTime;
}