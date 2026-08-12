package com.xytang.system.rpc;

import com.xytang.common.core.constant.DubboConstant;
import com.xytang.common.dubbo.SocialRpcService;
import com.xytang.common.dubbo.UserBriefDTO;
import com.xytang.system.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

/**
 * 用户简要信息 RPC 提供者：对 blog（社交）暴露用户简要信息。
 *
 * <p>用户数据（system_user）在 system 服务，blog 经本接口跨服务读取；关注关系
 * （blog_follow）已迁入 blog 服务，isFollowing 由 blog 本地 FollowService 承担，本接口不再提供。
 * 仅返回展示所需字段（账号/昵称/头像/简介），不透传密码等敏感信息。</p>
 */
@DubboService(version = DubboConstant.V1)
@RequiredArgsConstructor
public class SocialRpcServiceImpl implements SocialRpcService {

    private final UserMapper userMapper;

    /**
     * 批量查询用户简要信息（登录账号/昵称/头像/简介），按 ID 查 system_user 后裁剪敏感字段。
     *
     * @param userIds 用户 ID 列表
     * @return 用户简要信息列表（不存在的用户不返回）
     */
    @Override
    public List<UserBriefDTO> getBriefByIds(List<Long> userIds) {
        return userMapper.selectBatchIds(userIds).stream()
                .map(user -> {
                    UserBriefDTO dto = new UserBriefDTO();
                    dto.setId(user.getId());
                    dto.setUsername(user.getUsername());
                    dto.setNickname(user.getNickname());
                    dto.setAvatar(user.getAvatar());
                    dto.setBio(user.getBio());
                    return dto;
                })
                .toList();
    }
}