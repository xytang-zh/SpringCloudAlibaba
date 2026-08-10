package com.xytang.common.dubbo;

import java.util.List;

/**
 * 用户简要信息 RPC 契约：供 blog（社交/私信）经 Dubbo 调 system 获取用户简要信息。
 *
 * <p>用户数据（system_user）在 system 服务，blog 经本接口跨服务读取，避免直接连 system 库；
 * 关注关系（blog_follow）已随社交模块迁入 blog 服务，isFollowing 由 blog 本地 FollowService 承担，
 * 不再经本 RPC。</p>
 */
public interface SocialRpcService {

    /**
     * 批量查询用户简要信息（登录账号/昵称/头像/简介）。
     *
     * @param userIds 用户 ID 列表
     * @return 用户简要信息列表（不存在的用户不返回）
     */
    List<UserBriefDTO> getBriefByIds(List<Long> userIds);
}