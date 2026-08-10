package com.xytang.blog.es;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.time.LocalDateTime;

/**
 * 博客文章索引文档（ES index: blog_article）。
 *
 * <p>仅索引已发布（status=3）文章，供前台全文检索。标题/摘要/正文文本字段使用
 * ik_max_word 中文分词，保证中文关键词可命中；ID/计数用数值类型，时间为日期类型。
 * 字段对齐 {@code Article} 实体（blog_article 表），不含分类/标签（本项目为专栏 columnId）。</p>
 */
@Data
@Document(indexName = "blog_article")
public class ArticleIndex {

    /** 文章 ID（雪花 ID，与 blog_article.id 一致） */
    @Id
    @Field(type = FieldType.Long)
    private Long id;

    /** 标题（搜索主体，ik 分词） */
    @Field(type = FieldType.Text, analyzer = "ik_max_word", searchAnalyzer = "ik_max_word")
    private String title;

    /** 摘要（列表页展示，ik 分词） */
    @Field(type = FieldType.Text, analyzer = "ik_max_word", searchAnalyzer = "ik_max_word")
    private String summary;

    /** 正文（Markdown 原文的纯文本，ik 分词） */
    @Field(type = FieldType.Text, analyzer = "ik_max_word", searchAnalyzer = "ik_max_word")
    private String content;

    /** 作者 ID */
    @Field(type = FieldType.Long)
    private Long authorId;

    /** 所属专栏 ID（可空） */
    @Field(type = FieldType.Long)
    private Long columnId;

    /** 状态（固定 3=已发布，仅灌入此状态数据） */
    @Field(type = FieldType.Integer)
    private Integer status;

    /** 阅读量（展示用） */
    @Field(type = FieldType.Long)
    private Long views;

    /** 点赞数（展示用） */
    @Field(type = FieldType.Long)
    private Long likes;

    /** 收藏数（展示用） */
    @Field(type = FieldType.Long)
    private Long favorites;

    /** 评论数（展示用） */
    @Field(type = FieldType.Long)
    private Long comments;

    /** 发布时间（倒序排序用，ISO-8601 毫秒格式） */
    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second_millis)
    private LocalDateTime publishTime;
}