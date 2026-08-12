package com.xytang.blog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xytang.blog.entity.Message;
import com.xytang.blog.mapper.MessageMapper;
import com.xytang.blog.service.NotificationService;
import com.xytang.blog.service.NotificationSseRegistry;
import com.xytang.blog.vo.MessageVO;
import com.xytang.common.core.constant.DubboConstant;
import com.xytang.common.core.exception.BizException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.dubbo.NotificationRpcDTO;
import com.xytang.common.dubbo.SocialRpcService;
import com.xytang.common.dubbo.UserBriefDTO;
import com.xytang.common.redis.util.RedisOperator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 站内消息通知服务实现。
 *
 * <p>未读计数以 Redis（String）为准：事件产生 INCR、标记已读 DECR（下限 0）、全部已读 DEL；
 * Redis 缺失时以 DB {@code COUNT(is_read=0)} 回源并回写，保证计数与详情最终一致。
 * 消息列表查询批量回查触发方昵称/头像（经 system Dubbo），避免 N+1。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    /** 未读计数 Redis Key 前缀（遵循缓存 Key 规范 spring-cloud:{service}:{biz}:{id}） */
    private static final String UNREAD_KEY_PREFIX = "spring-cloud:blog:msg:unread:";

    private final MessageMapper messageMapper;
    private final RedisOperator redisOperator;
    /** 未读数 SSE 注册表（仅推送在线连接，无连接零开销） */
    private final NotificationSseRegistry notificationSseRegistry;

    /** 用户简要信息 RPC（system 服务提供，跨服务获取触发方昵称/头像） */
    @DubboReference(
            version = DubboConstant.V1,
            check = false,
            timeout = DubboConstant.DEFAULT_TIMEOUT,
            retries = DubboConstant.DEFAULT_RETRIES_WRITE
    )
    private SocialRpcService socialRpcService;

    /**
     * 生成站内消息：触发方昵称未由调用方提供时经 system Dubbo 补齐，随后写库 + Redis 未读 INCR。
     *
     * @param dto 通知上下文
     */
    @Override
    public void notify(NotificationRpcDTO dto) {
        // 1. 触发方昵称未由调用方提供时补齐（调用方多为本服务事件方，避免其再查用户信息）
        String senderNickname = dto.getSenderNickname();
        if (!StringUtils.hasText(senderNickname)) {
            try {
                List<UserBriefDTO> senders = socialRpcService.getBriefByIds(List.of(dto.getSenderId()));
                senderNickname = senders.isEmpty() ? "" : senders.get(0).getNickname();
            } catch (RpcException e) {
                log.warn("notify 查询发送方昵称 RPC 失败，降级为空串，senderId={}", dto.getSenderId(), e);
                senderNickname = "";
            }
        }
        // 2. 落库（雪花 ID 由 MyBatis-Plus 主键策略生成）
        Message message = new Message();
        message.setReceiverId(dto.getReceiverId());
        message.setSenderId(dto.getSenderId());
        message.setEventType(dto.getEventType());
        message.setTargetType(dto.getTargetType());
        message.setTargetId(dto.getTargetId());
        message.setTargetTitle(dto.getTargetTitle());
        message.setIsRead(false);
        message.setCreatedTime(LocalDateTime.now());
        messageMapper.insert(message);
        // 3. 未读数 INCR（Key 不存在时从 0 加 1；Redis 故障降级 0，DB 回源最终一致）
        redisOperator.increment(unreadKey(dto.getReceiverId()));
        // 4. 实时推送未读数（仅当接收方存在活跃 SSE 连接时查询计数，注册表为空零开销）
        if (notificationSseRegistry.hasConnection(dto.getReceiverId())) {
            notificationSseRegistry.pushUnreadCount(dto.getReceiverId(), getUnreadCount(dto.getReceiverId()));
        }
    }

    /**
     * 未读数：Redis 优先；缺失时 DB 回源并回写缓存。
     *
     * @param userId 用户 ID
     * @return 未读数
     */
    @Override
    public long getUnreadCount(Long userId) {
        String cached = redisOperator.get(unreadKey(userId));
        if (cached != null) {
            return Long.parseLong(cached);
        }
        Long count = messageMapper.selectCount(new LambdaQueryWrapper<Message>()
                .eq(Message::getReceiverId, userId)
                .eq(Message::getIsRead, false));
        redisOperator.set(unreadKey(userId), String.valueOf(count));
        return count;
    }

    /**
     * 分页查询消息列表（时间倒序），批量回查触发方昵称/头像。
     *
     * @param userId 用户 ID
     * @param page   页码
     * @param size   每页条数
     * @return 消息分页结果
     */
    @Override
    public PageResult<MessageVO> pageMessages(Long userId, int page, int size) {
        Page<Message> pageObj = new Page<>(page, size);
        IPage<Message> result = messageMapper.selectPage(pageObj, new LambdaQueryWrapper<Message>()
                .eq(Message::getReceiverId, userId)
                .orderByDesc(Message::getCreatedTime));
        List<Message> records = result.getRecords();
        // 批量查触发方用户信息（经 system Dubbo），避免逐条查询造成 N+1
        List<Long> senderIds = records.stream().map(Message::getSenderId).distinct().toList();
        final Map<Long, UserBriefDTO> senders;
        if (senderIds.isEmpty()) {
            senders = Map.of();
        } else {
            Map<Long, UserBriefDTO> resolved;
            try {
                resolved = socialRpcService.getBriefByIds(senderIds).stream()
                        .collect(Collectors.toMap(UserBriefDTO::getId, Function.identity()));
            } catch (RpcException e) {
                log.warn("pageMessages 查询发送方信息 RPC 失败，降级为匿名展示，count={}", senderIds.size(), e);
                resolved = Map.of();
            }
            senders = resolved;
        }
        List<MessageVO> list = records.stream()
                .map(message -> toVO(message, senders.get(message.getSenderId())))
                .toList();
        return PageResult.of(list, result.getTotal(), page, size);
    }

    /**
     * 标记单条已读（幂等）：仅允许操作属于本人的消息，越权抛无权限。
     *
     * @param userId    当前登录用户 ID
     * @param messageId 消息 ID
     */
    @Override
    public void markRead(Long userId, Long messageId) {
        Message message = messageMapper.selectById(messageId);
        if (message == null || !Objects.equals(message.getReceiverId(), userId)) {
            throw new BizException(BizCode.AUTH_PERMISSION_DENIED, "无权操作该消息");
        }
        if (!Boolean.TRUE.equals(message.getIsRead())) {
            message.setIsRead(true);
            messageMapper.updateById(message);
            // 未读数 DECR，下限 0（避免并发下减为负数；Redis 故障降级 0 不减，最终 DB count 为准）
            Long after = redisOperator.decrement(unreadKey(userId));
            if (after < 0) {
                redisOperator.set(unreadKey(userId), "0");
            }
        }
    }

    /**
     * 一键全部已读：DB 批量置已读 + Redis 未读 Key 删除（计数清零）。
     *
     * @param userId 当前登录用户 ID
     */
    @Override
    public void markAllRead(Long userId) {
        Message update = new Message();
        update.setIsRead(true);
        messageMapper.update(update, new LambdaUpdateWrapper<Message>()
                .eq(Message::getReceiverId, userId)
                .eq(Message::getIsRead, false));
        redisOperator.delete(unreadKey(userId));
    }

    /**
     * 组装消息 VO。
     *
     * @param message 消息实体
     * @param sender  触发方用户（可能为 null，如用户已删除）
     * @return 消息 VO
     */
    private MessageVO toVO(Message message, UserBriefDTO sender) {
        MessageVO vo = new MessageVO();
        vo.setId(message.getId());
        vo.setSenderId(message.getSenderId());
        vo.setSenderNickname(sender == null ? "" : sender.getNickname());
        vo.setSenderAvatar(sender == null ? "" : sender.getAvatar());
        vo.setEventType(message.getEventType());
        vo.setTargetType(message.getTargetType());
        vo.setTargetId(message.getTargetId());
        vo.setTargetTitle(message.getTargetTitle());
        vo.setIsRead(message.getIsRead());
        vo.setCreatedTime(message.getCreatedTime());
        return vo;
    }

    /**
     * 拼装未读计数 Redis Key。
     *
     * @param userId 用户 ID
     * @return Key
     */
    private String unreadKey(Long userId) {
        return UNREAD_KEY_PREFIX + userId;
    }
}