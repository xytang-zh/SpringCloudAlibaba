package com.xytang.common.dubbo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 站内消息通知 RPC 入参（跨服务：comment/article → system 通知中心）。
 *
 * <p>事件产生方（评论/点赞/收藏/订阅/关注）把必要的上下文传给 system 通知中心，
 * 由 system 负责落库 + 未读计数。senderNickname 可选：为空时由 system 本地查用户表补齐，
 * 避免事件产生方重复调用用户信息 RPC。</p>
 */
@Data
public class NotificationRpcDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 事件类型：评论我的文章 */
    public static final String EVENT_COMMENT = "COMMENT";
    /** 事件类型：回复我的评论 */
    public static final String EVENT_REPLY = "REPLY";
    /** 事件类型：点赞我的文章 */
    public static final String EVENT_LIKE = "LIKE";
    /** 事件类型：收藏我的文章 */
    public static final String EVENT_FAVORITE = "FAVORITE";
    /** 事件类型：订阅我的专栏 */
    public static final String EVENT_SUBSCRIBE_COLUMN = "SUBSCRIBE_COLUMN";
    /** 事件类型：有人关注我 */
    public static final String EVENT_FOLLOW = "FOLLOW";

    /** 目标类型：文章 */
    public static final String TARGET_ARTICLE = "ARTICLE";
    /** 目标类型：专栏 */
    public static final String TARGET_COLUMN = "COLUMN";
    /** 目标类型：用户 */
    public static final String TARGET_USER = "USER";

    /** 接收方用户 ID（被通知人） */
    private Long receiverId;

    /** 触发方用户 ID（谁产生的行为） */
    private Long senderId;

    /** 触发方昵称（可选，为空时 system 本地补齐） */
    private String senderNickname;

    /** 事件类型：COMMENT/REPLY/LIKE/FAVORITE/SUBSCRIBE_COLUMN/FOLLOW */
    private String eventType;

    /** 目标类型：ARTICLE/COLUMN/USER */
    private String targetType;

    /** 目标 ID（文章/专栏/用户 雪花 ID） */
    private Long targetId;

    /** 目标摘要（文章标题/专栏名称），用于消息列表展示 */
    private String targetTitle;
}