package com.xytang.blog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xytang.blog.entity.Follow;
import com.xytang.blog.mapper.ArticleMapper;
import com.xytang.blog.mapper.FollowMapper;
import com.xytang.blog.service.FollowService;
import com.xytang.blog.service.NotificationService;
import com.xytang.blog.vo.UserVO;
import com.xytang.common.core.constant.DubboConstant;
import com.xytang.common.core.exception.BizException;
import com.xytang.common.core.exception.UserNotFoundException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.dubbo.NotificationRpcDTO;
import com.xytang.common.dubbo.SocialRpcService;
import com.xytang.common.dubbo.UserBriefDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户关注服务实现：关注/取关（幂等）、粉丝/关注列表、我的资料。
 *
 * <p>设计要点：关注关系（blog_follow）本地读写，唯一索引保证幂等，并发重复插入由
 * {@code DuplicateKeyException} 兜底；用户基础信息（账号/昵称/头像/简介）经 system 服务
 * Dubbo（SocialRpcService）批量获取，避免连 system 库；列表查询批量取用户信息避免 N+1。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FollowServiceImpl implements FollowService {

    /** 批量扫描用户阈值：避免极端场景一次 IN 过多 ID，当前 MVP 单页 ≤100 无需分片，仅用于消除 MagicNumber */
    private static final int SCAN_BATCH_USER = 500;

    private final FollowMapper followMapper;
    private final NotificationService notificationService;
    private final ArticleMapper articleMapper;

    /** 用户基础信息 RPC（system 服务提供，跨服务读取 system_user） */
    @DubboReference(
            version = DubboConstant.V1,
            check = false,
            timeout = DubboConstant.DEFAULT_TIMEOUT,
            retries = DubboConstant.DEFAULT_RETRIES_WRITE
    )
    private SocialRpcService socialRpcService;

    /**
     * 关注/取消关注（幂等）：已关注则取关并返回 false，未关注则关注并返回 true。
     *
     * @param targetUserId 被关注用户 ID
     * @param userId       当前登录用户 ID
     * @return true=本次已关注，false=本次已取消（含并发兜底）
     * @throws BizException           关注自己时抛出
     * @throws UserNotFoundException 目标用户不存在时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggleFollow(Long targetUserId, Long userId) {
        // 1. 禁止关注自己，避免产生自环关注关系
        if (Objects.equals(targetUserId, userId)) {
            throw new BizException(BizCode.PARAM_ERROR, "禁止关注自己");
        }
        // 2. 校验目标用户存在，防止关注不存在的账号
        requireUser(targetUserId);
        // 3. 查询当前用户与该目标是否已存在关注关系（LIMIT 1 兜底唯一约束）
        Follow record = followMapper.selectOne(new LambdaQueryWrapper<Follow>()
                .eq(Follow::getFollowerId, userId)
                .eq(Follow::getFolloweeId, targetUserId)
                .last("LIMIT 1"));
        if (record == null) {
            // 4. 未关注：插入关注关系；并发重复插入由唯一索引兜底，DuplicateKeyException 视为已关注保持幂等
            Follow insert = new Follow();
            insert.setFollowerId(userId);
            insert.setFolloweeId(targetUserId);
            try {
                followMapper.insert(insert);
                // 关注成功通知被关注者（尽力而为，失败仅日志不影响主流程）
                notifyFollowed(targetUserId, userId);
                return true;
            } catch (DuplicateKeyException e) {
                return false;
            }
        }
        // 5. 已关注：删除既有关系，实现取关
        followMapper.deleteById(record.getId());
        return false;
    }

    // 关注成功后通知被关注者（本服务内部调用，失败仅记日志不影响主流程）
    private void notifyFollowed(Long targetUserId, Long followerId) {
        try {
            NotificationRpcDTO dto = new NotificationRpcDTO();
            dto.setReceiverId(targetUserId);
            dto.setSenderId(followerId);
            dto.setEventType(NotificationRpcDTO.EVENT_FOLLOW);
            dto.setTargetType(NotificationRpcDTO.TARGET_USER);
            dto.setTargetId(followerId);
            dto.setTargetTitle("");
            notificationService.notify(dto);
        } catch (RpcException e) {
            log.warn("关注通知发送失败: {}", e.getMessage());
        }
    }

    /**
     * 分页查询粉丝列表（关注了该用户的人）。
     *
     * @param userId 目标用户 ID
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return 粉丝用户分页结果
     * @throws UserNotFoundException 目标用户不存在时抛出
     */
    @Override
    public PageResult<UserVO> pageFollowers(Long userId, int page, int size) {
        requireUser(userId);
        // 1. 分页查询 followeeId = userId 的关注记录，即"谁关注了该用户"
        Page<Follow> followPage = new Page<>(page, size);
        IPage<Follow> result = followMapper.selectPage(followPage, new LambdaQueryWrapper<Follow>()
                .eq(Follow::getFolloweeId, userId)
                .orderByDesc(Follow::getCreateTime));
        // 2. 提取粉丝 ID 批量查询用户信息，避免逐条查询造成 N+1
        List<Long> ids = result.getRecords().stream()
                .map(Follow::getFollowerId)
                .collect(Collectors.toList());
        List<UserVO> list = resolveUsers(ids);
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 分页查询关注列表（该用户关注的人）。
     *
     * @param userId 目标用户 ID
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @return 关注用户分页结果
     * @throws UserNotFoundException 目标用户不存在时抛出
     */
    @Override
    public PageResult<UserVO> pageFollowing(Long userId, int page, int size) {
        requireUser(userId);
        // 1. 分页查询 followerId = userId 的关注记录，即"该用户关注了谁"
        Page<Follow> followPage = new Page<>(page, size);
        IPage<Follow> result = followMapper.selectPage(followPage, new LambdaQueryWrapper<Follow>()
                .eq(Follow::getFollowerId, userId)
                .orderByDesc(Follow::getCreateTime));
        // 2. 提取被关注者 ID 批量查询用户信息，避免逐条查询造成 N+1
        List<Long> ids = result.getRecords().stream()
                .map(Follow::getFolloweeId)
                .collect(Collectors.toList());
        List<UserVO> list = resolveUsers(ids);
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 查询用户完整资料（含关注数/粉丝数/获赞数统计）。
     *
     * <p>获赞数（该用户所有文章被点赞总数）仅在此处统计；粉丝/关注列表场景
     * 复用 {@link #toVO} 不填充 likeCount，避免逐用户聚合文章点赞造成额外开销。</p>
     *
     * @param userId 用户 ID
     * @return 用户资料 VO
     * @throws UserNotFoundException 用户不存在时抛出
     */
    @Override
    public UserVO getProfile(Long userId) {
        List<UserBriefDTO> users;
        try {
            users = socialRpcService.getBriefByIds(List.of(userId));
        } catch (RpcException e) {
            log.warn("getProfile RPC 失败，降级为用户不存在，userId={}", userId, e);
            users = List.of();
        }
        if (users.isEmpty()) {
            throw new UserNotFoundException();
        }
        Map<Long, Long> followCountMap = batchFollowCountMap(Set.of(userId));
        Map<Long, Long> followerCountMap = batchFollowerCountMap(Set.of(userId));
        UserVO vo = toVO(users.get(0), followCountMap, followerCountMap);
        vo.setLikeCount(articleMapper.selectLikeCountSum(userId));
        return vo;
    }

    /**
     * 判断是否存在单向关注关系（blog_follow 存在 follower→followee 记录）。
     *
     * @param followerId 关注者 ID
     * @param followeeId 被关注者 ID
     * @return true=已关注 false=未关注
     */
    @Override
    public boolean isFollowing(Long followerId, Long followeeId) {
        return followMapper.selectCount(new LambdaQueryWrapper<Follow>()
                .eq(Follow::getFollowerId, followerId)
                .eq(Follow::getFolloweeId, followeeId)) > 0;
    }

    // 强制目标用户存在：不存在直接抛 UserNotFoundException，避免后续关联数据悬挂
    private void requireUser(Long userId) {
        boolean empty;
        try {
            empty = socialRpcService.getBriefByIds(List.of(userId)).isEmpty();
        } catch (RpcException e) {
            log.warn("requireUser RPC 失败，降级为用户不存在，userId={}", userId, e);
            empty = true;
        }
        if (empty) {
            throw new UserNotFoundException();
        }
    }

    // 批量查询用户并转 VO；空集合直接返回空列表，避免生成 IN () 的非法 SQL
    private List<UserVO> resolveUsers(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        // 两次 GROUP BY 聚合计数：替代原先每条记录两次 COUNT（10 条记录 = 20 次 SQL → 现在固定 2 次）
        Set<Long> idSet = ids.stream().limit(SCAN_BATCH_USER).collect(Collectors.toSet());
        Map<Long, Long> followCountMap = batchFollowCountMap(idSet);
        Map<Long, Long> followerCountMap = batchFollowerCountMap(idSet);
        try {
            return socialRpcService.getBriefByIds(ids).stream()
                    .map(u -> toVO(u, followCountMap, followerCountMap))
                    .collect(Collectors.toList());
        } catch (RpcException e) {
            log.warn("resolveUsers RPC 失败，降级为空列表，ids={}", ids, e);
            return List.of();
        }
    }

    /**
     * 批量统计「每个用户关注了多少人」并转 Map，无关注记录默认 0。
     *
     * @param userIds 待统计用户 ID 集合
     * @return userId → followCount（出度）Map，never null
     */
    private Map<Long, Long> batchFollowCountMap(Set<Long> userIds) {
        if (CollectionUtils.isEmpty(userIds)) {
            return Collections.emptyMap();
        }
        List<Map<String, Object>> rows = followMapper.selectFollowCountGroupByUserIds(userIds);
        Map<Long, Long> map = new HashMap<>(userIds.size());
        for (Map<String, Object> row : rows) {
            Long userId = ((Number) row.get("user_id")).longValue();
            Long cnt = ((Number) row.get("cnt")).longValue();
            map.put(userId, cnt);
        }
        return map;
    }

    /**
     * 批量统计「每个用户有多少粉丝」并转 Map，无粉丝记录默认 0。
     *
     * @param userIds 待统计用户 ID 集合
     * @return userId → followerCount（入度）Map，never null
     */
    private Map<Long, Long> batchFollowerCountMap(Set<Long> userIds) {
        if (CollectionUtils.isEmpty(userIds)) {
            return Collections.emptyMap();
        }
        List<Map<String, Object>> rows = followMapper.selectFollowerCountGroupByUserIds(userIds);
        Map<Long, Long> map = new HashMap<>(userIds.size());
        for (Map<String, Object> row : rows) {
            Long userId = ((Number) row.get("user_id")).longValue();
            Long cnt = ((Number) row.get("cnt")).longValue();
            map.put(userId, cnt);
        }
        return map;
    }

    // DTO 转 VO：关注数/粉丝数从批量聚合 Map 中 O(1) 取值，避免逐用户 COUNT SQL
    private UserVO toVO(UserBriefDTO user, Map<Long, Long> followCountMap, Map<Long, Long> followerCountMap) {
        Long id = user.getId();
        return UserVO.builder()
            .id(id)
            .username(user.getUsername())
            .nickname(user.getNickname())
            .avatar(user.getAvatar())
            .bio(user.getBio())
            .followCount(followCountMap.getOrDefault(id, 0L))
            .followerCount(followerCountMap.getOrDefault(id, 0L))
            .build();
    }
}