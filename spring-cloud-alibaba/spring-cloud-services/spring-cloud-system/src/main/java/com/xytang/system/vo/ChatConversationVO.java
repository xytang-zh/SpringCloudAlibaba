package com.xytang.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 私信会话出参 VO（会话列表项）。
 *
 * <p>以当前登录用户视角展示"对方"信息（昵称/头像/在线状态）、最近消息摘要与本会话未读条数。</p>
 */
@Data
@Schema(description = "私信会话")
public class ChatConversationVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 会话 ID（雪花 ID） */
    @Schema(description = "会话 ID")
    private Long id;

    /** 对方用户 ID */
    @Schema(description = "对方用户 ID")
    private Long otherUserId;

    /** 对方昵称 */
    @Schema(description = "对方昵称")
    private String otherNickname;

    /** 对方头像 */
    @Schema(description = "对方头像")
    private String otherAvatar;

    /** 对方是否在线 */
    @Schema(description = "对方是否在线")
    private Boolean online;

    /** 最近消息摘要 */
    @Schema(description = "最近消息摘要")
    private String lastMessageTxt;

    /** 最近消息时间 */
    @Schema(description = "最近消息时间")
    private LocalDateTime lastMessageTime;

    /** 当前用户在该会话的未读条数 */
    @Schema(description = "当前用户未读条数")
    private Integer unreadCount;
}