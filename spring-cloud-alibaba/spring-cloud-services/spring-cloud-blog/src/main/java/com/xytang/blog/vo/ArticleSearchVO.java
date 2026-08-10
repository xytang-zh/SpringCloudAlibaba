package com.xytang.blog.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文章搜索结果出参（含高亮片段）。
 *
 * <p>title/contentSnippet 为 ES 高亮后的片段（命中词以 {@code <em>} 包裹），
 * 无命中高亮时回退索引原文；雪花 ID 序列化为 String 供前端安全接收。</p>
 */
@Data
@Schema(description = "文章搜索结果项")
public class ArticleSearchVO {

    @Schema(description = "文章 ID（雪花 ID，String）")
    private String id;

    @Schema(description = "标题（命中词高亮）")
    private String title;

    @Schema(description = "正文命中片段（命中词高亮）")
    private String contentSnippet;

    @Schema(description = "作者 ID（雪花 ID，String）")
    private String authorId;

    @Schema(description = "发布时间")
    private LocalDateTime publishTime;

    @Schema(description = "阅读量")
    private Long views;

    @Schema(description = "点赞数")
    private Long likes;
}