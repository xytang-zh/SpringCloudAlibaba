package com.xytang.blog.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 浏览历史记录（ID 为 String，避免 JS 精度丢失）。
 *
 * <p>在 Mongo 浏览历史文档字段基础上，补充文章内容预览/发布时间/互动计数，
 * 供前端以与首页文章卡片一致的样式渲染；文章已删除时互动字段按 0 兜底。</p>
 */
@Data
@Schema(description = "浏览历史记录")
public class BrowseHistoryVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 文章 ID */
    @Schema(description = "文章 ID")
    private String articleId;

    /** 文章标题（浏览时快照，文章删除后仍可展示） */
    @Schema(description = "文章标题")
    private String articleTitle;

    /** 文章作者 ID */
    @Schema(description = "作者 ID")
    private String authorId;

    /** 最近浏览时间 */
    @Schema(description = "最近浏览时间")
    private LocalDateTime browseTime;

    /** 文章内容预览（由正文自动生成，不入库） */
    @Schema(description = "文章内容预览")
    private String excerpt;

    /** 文章发布时间 */
    @Schema(description = "发布时间")
    private LocalDateTime publishTime;

    /** 阅读量 */
    @Schema(description = "阅读量")
    private Long views;

    /** 点赞数 */
    @Schema(description = "点赞数")
    private Long likes;

    /** 收藏数 */
    @Schema(description = "收藏数")
    private Long favorites;

    /** 评论数 */
    @Schema(description = "评论数")
    private Long comments;
}