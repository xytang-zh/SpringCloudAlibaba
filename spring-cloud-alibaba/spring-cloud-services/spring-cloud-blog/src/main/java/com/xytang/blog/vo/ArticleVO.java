package com.xytang.blog.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 文章列表项（ID 为 String，避免 JS 精度丢失）。
 */
@Data
@Schema(description = "文章列表项")
public class ArticleVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "文章 ID")
    private String id;

    @Schema(description = "标题")
    private String title;

    @Schema(description = "内容预览（由正文自动生成，不入库）")
    private String excerpt;

    @Schema(description = "封面图 URL")
    private String coverImage;

    @Schema(description = "作者 ID")
    private String authorId;

    @Schema(description = "状态（字符码：DRAFT/PENDING/PUBLISHED/REJECTED）")
    private String status;

    @Schema(description = "状态文本（如：草稿/已发布）")
    private String statusText;

    @Schema(description = "阅读量")
    private Long views;

    @Schema(description = "点赞数")
    private Long likes;

    @Schema(description = "收藏数")
    private Long favorites;

    @Schema(description = "评论数")
    private Long comments;

    @Schema(description = "发布时间")
    private LocalDateTime publishTime;

    @Schema(description = "是否精选（运营位标记）")
    private Boolean featured;

    @Schema(description = "是否隐藏（隐藏文章退出公开浏览与搜索）")
    private Boolean hidden;
}
