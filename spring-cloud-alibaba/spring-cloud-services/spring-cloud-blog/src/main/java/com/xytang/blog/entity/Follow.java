package com.xytang.blog.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户关注关系（follower_id + followee_id 唯一，保证幂等）。
 */
@Data
@TableName("blog_follow")
public class Follow implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 关注关系 ID（雪花 ID） */
    @TableId
    private Long id;

    /** 关注者（粉丝）用户 ID（system_user.id，逻辑引用） */
    private Long followerId;
    /** 被关注者用户 ID（system_user.id，逻辑引用） */
    private Long followeeId;
    /** 关注时间 */
    private LocalDateTime createTime;
}