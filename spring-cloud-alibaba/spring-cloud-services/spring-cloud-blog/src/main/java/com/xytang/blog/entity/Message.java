package com.xytang.blog.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 站内消息通知（blog_message）。
 *
 * <p>六类社交事件（评论/回复/点赞/收藏/订阅专栏/关注）为接收方生成一条记录；
 * 未读数以 Redis 为准（增量 INCR/DECR），本表 is_read 为权威详情。</p>
 */
@Data
@TableName("blog_message")
public class Message implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 消息 ID（雪花 ID） */
    @TableId
    private Long id;

    /** 接收方用户 ID（被通知人） */
    private Long receiverId;

    /** 触发方用户 ID（谁产生的行为） */
    private Long senderId;

    /** 事件类型：COMMENT/REPLY/LIKE/FAVORITE/SUBSCRIBE_COLUMN/FOLLOW */
    private String eventType;

    /** 目标类型：ARTICLE/COLUMN/USER */
    private String targetType;

    /** 目标 ID（文章/专栏/用户 雪花 ID） */
    private Long targetId;

    /** 目标摘要（文章标题/专栏名称），用于消息列表展示 */
    private String targetTitle;

    /** 是否已读：false=未读 true=已读 */
    private Boolean isRead;

    /** 消息生成时间 */
    private LocalDateTime createdTime;
}