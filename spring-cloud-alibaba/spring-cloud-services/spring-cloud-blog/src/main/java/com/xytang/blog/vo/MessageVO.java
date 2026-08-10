package com.xytang.blog.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 站内消息通知出参 VO（消息列表项）。
 *
 * <p>含触发方昵称/头像（列表查询时经 system Dubbo 批量补齐），前端据此展示消息来源与未读高亮。</p>
 */
@Data
@Schema(description = "站内消息通知")
public class MessageVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 消息 ID（雪花 ID，String 序列化避免精度丢失） */
    @Schema(description = "消息 ID")
    private Long id;

    /** 触发方用户 ID */
    @Schema(description = "触发方用户 ID")
    private Long senderId;

    /** 触发方昵称 */
    @Schema(description = "触发方昵称")
    private String senderNickname;

    /** 触发方头像 */
    @Schema(description = "触发方头像")
    private String senderAvatar;

    /** 事件类型：COMMENT/REPLY/LIKE/FAVORITE/SUBSCRIBE_COLUMN/FOLLOW */
    @Schema(description = "事件类型")
    private String eventType;

    /** 目标类型：ARTICLE/COLUMN/USER */
    @Schema(description = "目标类型")
    private String targetType;

    /** 目标 ID（跳转目标） */
    @Schema(description = "目标 ID")
    private Long targetId;

    /** 目标摘要（文章标题/专栏名称） */
    @Schema(description = "目标摘要")
    private String targetTitle;

    /** 是否已读 */
    @Schema(description = "是否已读")
    private Boolean isRead;

    /** 消息生成时间 */
    @Schema(description = "消息生成时间")
    private LocalDateTime createdTime;
}