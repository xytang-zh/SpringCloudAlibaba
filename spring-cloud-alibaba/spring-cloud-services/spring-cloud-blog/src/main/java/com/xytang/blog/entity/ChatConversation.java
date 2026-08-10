package com.xytang.blog.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 私信会话（blog_chat_conversation）。
 *
 * <p>会话双方按 userId 从小到大归一化（user_a &lt; user_b），UNIQUE(user_a, user_b) 保证同一对用户只有一条会话；
 * unread_a/unread_b 记录双方未读条数，last_message_* 冗余最近消息用于会话列表展示。</p>
 */
@Data
@TableName("blog_chat_conversation")
public class ChatConversation implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 会话 ID（雪花 ID） */
    @TableId
    private Long id;

    /** 会话方 A 用户 ID（userId 较小方） */
    private Long userA;

    /** 会话方 B 用户 ID（userId 较大方） */
    private Long userB;

    /** 最近一条消息 ID（作游标增量拉取的基点） */
    private Long lastMessageId;

    /** 最近消息时间（会话列表倒序排序） */
    private LocalDateTime lastMessageTime;

    /** 最近消息摘要（会话列表展示，文本取前若干字符、图片标为 [图片]） */
    private String lastMessageTxt;

    /** user_a 的未读条数 */
    private Integer unreadA;

    /** user_b 的未读条数 */
    private Integer unreadB;

    /** 会话创建时间 */
    private LocalDateTime createdTime;
}