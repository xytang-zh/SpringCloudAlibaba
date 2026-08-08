package com.xytang.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 私信消息出参 VO。
 */
@Data
@Schema(description = "私信消息")
public class ChatMessageVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 消息 ID（雪花 ID，兼作增量拉取游标） */
    @Schema(description = "消息 ID")
    private Long id;

    /** 所属会话 ID */
    @Schema(description = "会话 ID")
    private Long conversationId;

    /** 发送方用户 ID */
    @Schema(description = "发送方用户 ID")
    private Long senderId;

    /** 接收方用户 ID */
    @Schema(description = "接收方用户 ID")
    private Long receiverId;

    /** 消息类型：1=文本 2=图片 */
    @Schema(description = "消息类型")
    private Integer msgType;

    /** 文本内容（msg_type=1） */
    @Schema(description = "文本内容")
    private String content;

    /** 图片 URL（msg_type=2） */
    @Schema(description = "图片 URL")
    private String imageUrl;

    /** 发送时间 */
    @Schema(description = "发送时间")
    private LocalDateTime createdTime;
}