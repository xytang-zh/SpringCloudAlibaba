package com.xytang.comment.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论搜索结果出参（含高亮片段）。
 *
 * <p>content 为 ES 高亮后的片段（命中词以 {@code <em>} 包裹），无命中高亮时回退索引原文；
 * 雪花 ID 序列化为 String 供前端安全接收。</p>
 */
@Data
@Schema(description = "评论搜索结果项")
public class CommentSearchVO {

    @Schema(description = "评论 ID（雪花 ID，String）")
    private String id;

    @Schema(description = "所属文章 ID（雪花 ID，String）")
    private String articleId;

    @Schema(description = "所属文章标题")
    private String articleTitle;

    @Schema(description = "评论人昵称")
    private String nickname;

    @Schema(description = "评论内容（命中词高亮）")
    private String content;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}