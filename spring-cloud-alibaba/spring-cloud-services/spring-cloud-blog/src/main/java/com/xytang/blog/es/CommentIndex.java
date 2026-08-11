package com.xytang.blog.es;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.time.LocalDateTime;

/**
 * 博客评论索引文档（ES index: blog_comment）。
 *
 * <p>仅索引对外可见（status=2）评论，供全文检索。评论内容使用 ik_max_word 中文分词，
 * 所属文章标题/昵称用 keyword（精确匹配与展示），其余按类型映射。
 * 字段对齐 {@code Comment} 实体（blog_comment 表）。</p>
 */
@Data
@Document(indexName = "blog_comment")
public class CommentIndex {

    /** 评论 ID（雪花 ID，与 blog_comment.id 一致） */
    @Id
    @Field(type = FieldType.Long)
    private Long id;

    /** 所属文章 ID */
    @Field(type = FieldType.Long)
    private Long articleId;

    /** 所属文章标题（冗余存储，搜索结果展示用） */
    @Field(type = FieldType.Keyword)
    private String articleTitle;

    /** 评论人用户 ID */
    @Field(type = FieldType.Long)
    private Long userId;

    /** 评论人昵称（搜索结果展示用） */
    @Field(type = FieldType.Keyword)
    private String nickname;

    /** 评论内容（搜索主体，ik 分词） */
    @Field(type = FieldType.Text, analyzer = "ik_max_word", searchAnalyzer = "ik_max_word")
    private String content;

    /** 状态（固定 APPROVED=对外可见，创建即生效，仅灌入此状态数据） */
    @Field(type = FieldType.Keyword)
    private String status;

    /** 创建时间（倒序排序用，ISO-8601 毫秒格式） */
    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second_millis)
    private LocalDateTime createTime;
}