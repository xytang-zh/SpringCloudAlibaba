package com.xytang.blog.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 社交场景用户出参（关注/粉丝列表、我的资料）。
 *
 * <p>用户基础信息（账号/昵称/头像/简介）经 system 服务 Dubbo 获取；
 * 关注数/粉丝数由本服务 blog_follow 本地统计。</p>
 */
@Data
@Builder
@Schema(description = "社交用户视图对象（关注/粉丝列表）")
public class UserVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "用户 ID")
    private Long id;

    @Schema(description = "登录账号")
    private String username;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "头像 URL")
    private String avatar;

    @Schema(description = "个人简介")
    private String bio;

    @Schema(description = "关注数")
    private Long followCount;

    @Schema(description = "粉丝数")
    private Long followerCount;

    @Schema(description = "获赞数（该用户所有文章被点赞总数）")
    private Long likeCount;
}