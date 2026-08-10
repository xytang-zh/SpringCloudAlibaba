package com.xytang.blog.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 私信消息（blog_chat_message）。
 *
 * <p>msg_type：1=文本（content 存正文）、2=图片（image_url 存 MinIO 返回 URL）；
 * 雪花 ID 单调递增，天然作为游标增量拉取（断线重连补拉）的游标。</p>
 */
@Data
@TableName("blog_chat_message")
public class ChatMessage implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 消息 ID（雪花 ID，兼作增量拉取游标） */
    @TableId
    private Long id;

    /** 所属会话 ID（blog_chat_conversation.id） */
    private Long conversationId;

    /** 发送方用户 ID */
    private Long senderId;

    /** 接收方用户 ID */
    private Long receiverId;

    /** 消息类型：1=文本 2=图片 */
    private Integer msgType;

    /** 文本内容（msg_type=1 时） */
    private String content;

    /** 图片 URL（msg_type=2 时，MinIO 返回） */
    private String imageUrl;

    /** 发送时间 */
    private LocalDateTime createdTime;
}