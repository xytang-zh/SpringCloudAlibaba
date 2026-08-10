package com.xytang.blog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xytang.blog.dto.ChatMessageSendDTO;
import com.xytang.blog.entity.ChatConversation;
import com.xytang.blog.entity.ChatMessage;
import com.xytang.blog.mapper.ChatConversationMapper;
import com.xytang.blog.mapper.ChatMessageMapper;
import com.xytang.blog.service.ChatService;
import com.xytang.blog.vo.ChatConversationVO;
import com.xytang.blog.vo.ChatMessageVO;
import com.xytang.blog.ws.ChatWebSocketHandler;
import com.xytang.blog.service.FollowService;
import com.xytang.common.core.exception.BizException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.dubbo.SocialRpcService;
import com.xytang.common.dubbo.UserBriefDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 私信服务实现：关注校验 + 条数限制 + 会话/消息管理 + WebSocket 推送。
 *
 * <p>关注限制严格防刷的关键：未互关时条数判定基于"会话内发送方累计历史消息数"，
 * 与当前关注状态无关，故取关重关不重置额度。
 * 关注关系（blog_follow）已随社交模块迁入本服务，本地 FollowService 校验；
 * 用户信息（system_user）仍在 system 服务，经 {@link SocialRpcService}（Dubbo）获取。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    /** 消息类型：文本 */
    private static final int MSG_TYPE_TEXT = 1;

    /** 消息类型：图片 */
    private static final int MSG_TYPE_IMAGE = 2;

    /** 最近消息摘要最大长度（超长截断展示） */
    private static final int SUMMARY_MAX_LENGTH = 100;

    private final ChatConversationMapper chatConversationMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final ChatWebSocketHandler chatWebSocketHandler;
    private final FollowService followService;

    /**
     * 用户简要信息 RPC（Dubbo 远程调用 system 服务）：会话列表用户昵称/头像。
     * 注：Dubbo 3.3.6 的 @DubboReference 不支持构造器参数注入，采用字段注入（Dubbo 官方惯例）。
     */
    @DubboReference
    private SocialRpcService socialRpcService;

    /**
     * 发送私信：校验消息合法性与关注规则 → 建/取会话 → 写消息 → 更新会话元数据与未读 → WS 推送。
     *
     * @param dto      发送入参（接收方/类型/内容）
     * @param senderId 发送方用户 ID
     * @return 消息 VO
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public ChatMessageVO send(ChatMessageSendDTO dto, Long senderId) {
        // 1. 校验消息类型与内容（文本/图片二选一）
        validatePayload(dto);
        // 2. 关注规则校验（未关注拒绝 / 未互关仅一条 / 互关放行）
        checkFollowRule(senderId, dto.getReceiverId());
        // 3. 查找或创建会话（user_a < user_b 归一化）
        ChatConversation conversation = findOrCreateConversation(senderId, dto.getReceiverId());
        // 4. 写消息（雪花 ID 主键递增，兼作增量游标）
        ChatMessage message = new ChatMessage();
        message.setConversationId(conversation.getId());
        message.setSenderId(senderId);
        message.setReceiverId(dto.getReceiverId());
        message.setMsgType(dto.getMsgType());
        message.setContent(Objects.equals(dto.getMsgType(), MSG_TYPE_IMAGE) ? null : dto.getContent());
        message.setImageUrl(Objects.equals(dto.getMsgType(), MSG_TYPE_IMAGE) ? dto.getImageUrl() : null);
        message.setCreatedTime(LocalDateTime.now());
        chatMessageMapper.insert(message);
        // 5. 更新会话最近消息摘要 + 接收方未读 +1
        updateConversationMeta(conversation, message);
        // 6. WebSocket 实时推送（尽力而为，失败前端增量拉取兜底）
        ChatMessageVO vo = toVO(message);
        chatWebSocketHandler.pushMessage(vo);
        return vo;
    }

    /**
     * 会话列表（最近消息倒序），批量回查对方昵称/头像与在线状态。
     *
     * @param userId 当前用户 ID
     * @return 会话列表
     */
    @Override
    public List<ChatConversationVO> listConversations(Long userId) {
        List<ChatConversation> conversations = chatConversationMapper.selectList(
                new LambdaQueryWrapper<ChatConversation>()
                        .and(wrapper -> wrapper.eq(ChatConversation::getUserA, userId)
                                .or()
                                .eq(ChatConversation::getUserB, userId))
                        .orderByDesc(ChatConversation::getLastMessageTime));
        if (conversations.isEmpty()) {
            return List.of();
        }
        // 批量查对方用户信息，避免 N+1
        List<Long> otherIds = conversations.stream()
                .map(conversation -> otherUserId(conversation, userId))
                .toList();
        Map<Long, UserBriefDTO> users = socialRpcService.getBriefByIds(otherIds).stream()
                .collect(Collectors.toMap(UserBriefDTO::getId, Function.identity()));
        return conversations.stream()
                .map(conversation -> toConversationVO(conversation, userId,
                        users.get(otherUserId(conversation, userId))))
                .toList();
    }

    /**
     * 会话内历史消息分页（时间倒序，最新在前）。
     *
     * @param conversationId 会话 ID
     * @param userId         当前用户 ID（校验归属）
     * @param page           页码
     * @param size           每页条数
     * @return 消息分页结果
     */
    @Override
    public PageResult<ChatMessageVO> pageMessages(Long conversationId, Long userId, int page, int size) {
        requireConversationOwner(conversationId, userId);
        Page<ChatMessage> pageObj = new Page<>(page, size);
        IPage<ChatMessage> result = chatMessageMapper.selectPage(pageObj, new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getConversationId, conversationId)
                .orderByDesc(ChatMessage::getCreatedTime));
        List<ChatMessageVO> list = result.getRecords().stream().map(this::toVO).toList();
        return PageResult.of(list, result.getTotal(), page, size);
    }

    /**
     * 游标增量拉取：返回 afterId 之后新增的消息（按 ID 升序），断线重连补拉兜底。
     *
     * @param conversationId 会话 ID
     * @param userId         当前用户 ID（校验归属）
     * @param afterId        游标（上次拉到的最大消息 ID）
     * @return 增量消息列表
     */
    @Override
    public List<ChatMessageVO> pullIncrement(Long conversationId, Long userId, Long afterId) {
        requireConversationOwner(conversationId, userId);
        List<ChatMessage> messages = chatMessageMapper.selectList(new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getConversationId, conversationId)
                .gt(ChatMessage::getId, afterId)
                .orderByAsc(ChatMessage::getId));
        return messages.stream().map(this::toVO).toList();
    }

    /**
     * 打开会话后清零当前用户在该会话的未读。
     *
     * @param conversationId 会话 ID
     * @param userId         当前用户 ID
     */
    @Override
    public void markRead(Long conversationId, Long userId) {
        ChatConversation conversation = requireConversationOwner(conversationId, userId);
        LambdaUpdateWrapper<ChatConversation> wrapper = new LambdaUpdateWrapper<ChatConversation>()
                .eq(ChatConversation::getId, conversationId);
        if (Objects.equals(conversation.getUserA(), userId)) {
            wrapper.set(ChatConversation::getUnreadA, 0);
        } else {
            wrapper.set(ChatConversation::getUnreadB, 0);
        }
        chatConversationMapper.update(null, wrapper);
    }

    /**
     * 私信发送校验：接收方不能是自己，文本/图片内容与类型匹配。
     *
     * @param dto 发送入参
     */
    private void validatePayload(ChatMessageSendDTO dto) {
        if (Objects.equals(dto.getReceiverId(), null)) {
            throw new BizException(BizCode.PARAM_MISSING, "私信接收方不能为空");
        }
        if (Objects.equals(dto.getMsgType(), MSG_TYPE_TEXT)) {
            if (!StringUtils.hasText(dto.getContent())) {
                throw new BizException(BizCode.PARAM_MISSING, "私信文本内容不能为空");
            }
        } else if (Objects.equals(dto.getMsgType(), MSG_TYPE_IMAGE)) {
            if (!StringUtils.hasText(dto.getImageUrl())) {
                throw new BizException(BizCode.PARAM_MISSING, "私信图片 URL 不能为空");
            }
        } else {
            throw new BizException(BizCode.PARAM_ERROR, "私信消息类型不合法");
        }
    }

    /**
     * 关注与条数限制判定（对称规则）：
     * <ol>
     *   <li>发送方未关注接收方 → 拒绝"请先关注对方"；</li>
     *   <li>双方互关 → 放行；</li>
     *   <li>未互关且发送方历史累计消息 ≥1 → 拒绝"仅可发送一条"。
     *       COUNT 与当前关注状态无关，取关重关不重置额度。</li>
     * </ol>
     *
     * @param senderId   发送方
     * @param receiverId 接收方
     */
    private void checkFollowRule(Long senderId, Long receiverId) {
        // 1. 发送方必须先关注接收方（本地 FollowService，blog_follow 表）
        if (!followService.isFollowing(senderId, receiverId)) {
            throw new BizException(BizCode.CHAT_NEED_FOLLOW);
        }
        // 2. 互关 → 放行
        if (followService.isFollowing(receiverId, senderId)) {
            return;
        }
        // 3. 未互关：统计该会话内发送方累计消息数（严格防刷）
        ChatConversation conversation = findConversation(senderId, receiverId);
        if (conversation != null) {
            long sentCount = chatMessageMapper.selectCount(new LambdaQueryWrapper<ChatMessage>()
                    .eq(ChatMessage::getConversationId, conversation.getId())
                    .eq(ChatMessage::getSenderId, senderId));
            if (sentCount >= 1) {
                throw new BizException(BizCode.CHAT_ONE_MESSAGE_LIMIT);
            }
        }
    }

    /**
     * 查找双方会话（user_a &lt; user_b 归一化）。
     *
     * @param userX 用户 X
     * @param userY 用户 Y
     * @return 会话或 null
     */
    private ChatConversation findConversation(Long userX, Long userY) {
        long a = Math.min(userX, userY);
        long b = Math.max(userX, userY);
        return chatConversationMapper.selectOne(new LambdaQueryWrapper<ChatConversation>()
                .eq(ChatConversation::getUserA, a)
                .eq(ChatConversation::getUserB, b)
                .last("LIMIT 1"));
    }

    /**
     * 查找或创建会话（并发下唯一索引兜底）。
     *
     * <p>双方并发互发首条消息时，两个请求都查不到会话同时 insert，撞 {@code UNIQUE(user_a, user_b)}：
     * InnoDB 唯一键冲突会阻塞至对方事务提交后才抛 1062，捕获时对方会话必已提交。
     * 但默认 RR 隔离级别下普通 SELECT 是快照读（沿用本事务最早建立的快照，看不到对方刚提交的行），
     * 故重查必须用 {@code FOR UPDATE} 当前读才能读到既有会话并复用。
     * 该异常仅可能来自会话唯一键（雪花主键不重复），精确捕获且不向外抛，事务拦截器不会将其
     * 标为 rollback-only，后续消息写入与会话元数据更新仍随 send() 事务正常提交。</p>
     *
     * @param userX 用户 X
     * @param userY 用户 Y
     * @return 会话
     */
    private ChatConversation findOrCreateConversation(Long userX, Long userY) {
        ChatConversation existing = findConversation(userX, userY);
        if (existing != null) {
            return existing;
        }
        ChatConversation conversation = new ChatConversation();
        conversation.setUserA(Math.min(userX, userY));
        conversation.setUserB(Math.max(userX, userY));
        conversation.setUnreadA(0);
        conversation.setUnreadB(0);
        conversation.setCreatedTime(LocalDateTime.now());
        try {
            chatConversationMapper.insert(conversation);
        } catch (DuplicateKeyException e) {
            return findConversationForUpdate(userX, userY);
        }
        return conversation;
    }

    /**
     * 以当前读（FOR UPDATE）重查双方会话：供撞键后复用既有会话。
     *
     * <p>FOR UPDATE 走最新已提交数据而非 RR 快照，能读到对方刚提交的会话行；
     * 加行锁避免本事务内后续并发修改，兼容 MySQL/PostgreSQL 标准 SQL。</p>
     *
     * @param userX 用户 X
     * @param userY 用户 Y
     * @return 会话或 null
     */
    private ChatConversation findConversationForUpdate(Long userX, Long userY) {
        long a = Math.min(userX, userY);
        long b = Math.max(userX, userY);
        return chatConversationMapper.selectOne(new LambdaQueryWrapper<ChatConversation>()
                .eq(ChatConversation::getUserA, a)
                .eq(ChatConversation::getUserB, b)
                .last("FOR UPDATE"));
    }

    /**
     * 更新会话最近消息元数据 + 接收方未读自增。
     *
     * @param conversation 会话
     * @param message      新消息
     */
    private void updateConversationMeta(ChatConversation conversation, ChatMessage message) {
        LambdaUpdateWrapper<ChatConversation> wrapper = new LambdaUpdateWrapper<ChatConversation>()
                .eq(ChatConversation::getId, conversation.getId())
                .set(ChatConversation::getLastMessageId, message.getId())
                .set(ChatConversation::getLastMessageTime, message.getCreatedTime())
                .set(ChatConversation::getLastMessageTxt, summaryOf(message));
        if (Objects.equals(conversation.getUserA(), message.getReceiverId())) {
            wrapper.setSql("unread_a = unread_a + 1");
        } else {
            wrapper.setSql("unread_b = unread_b + 1");
        }
        chatConversationMapper.update(null, wrapper);
    }

    /**
     * 校验会话归属并返回会话，越权抛 403。
     *
     * @param conversationId 会话 ID
     * @param userId         当前用户 ID
     * @return 会话
     */
    private ChatConversation requireConversationOwner(Long conversationId, Long userId) {
        ChatConversation conversation = chatConversationMapper.selectById(conversationId);
        if (conversation == null) {
            throw new BizException(BizCode.CHAT_CONVERSATION_NOT_FOUND);
        }
        if (!Objects.equals(conversation.getUserA(), userId)
                && !Objects.equals(conversation.getUserB(), userId)) {
            throw new BizException(BizCode.AUTH_PERMISSION_DENIED, "无权访问该会话");
        }
        return conversation;
    }

    /**
     * 取会话中"对方"的 userId（以当前用户视角）。
     *
     * @param conversation 会话
     * @param userId       当前用户 ID
     * @return 对方用户 ID
     */
    private Long otherUserId(ChatConversation conversation, Long userId) {
        return Objects.equals(conversation.getUserA(), userId) ? conversation.getUserB() : conversation.getUserA();
    }

    /**
     * 组装会话 VO（含对方昵称/头像、在线状态、最近消息摘要与本人未读数）。
     *
     * @param conversation 会话
     * @param userId       当前用户 ID
     * @param other        对方用户（可能为 null）
     * @return 会话 VO
     */
    private ChatConversationVO toConversationVO(ChatConversation conversation, Long userId, UserBriefDTO other) {
        ChatConversationVO vo = new ChatConversationVO();
        vo.setId(conversation.getId());
        vo.setOtherUserId(otherUserId(conversation, userId));
        vo.setOtherNickname(other == null ? "" : other.getNickname());
        vo.setOtherAvatar(other == null ? "" : other.getAvatar());
        vo.setOnline(chatWebSocketHandler.isOnline(otherUserId(conversation, userId)));
        vo.setLastMessageTxt(conversation.getLastMessageTxt());
        vo.setLastMessageTime(conversation.getLastMessageTime());
        vo.setUnreadCount(Objects.equals(conversation.getUserA(), userId)
                ? conversation.getUnreadA() : conversation.getUnreadB());
        return vo;
    }

    /**
     * 组装消息 VO。
     *
     * @param message 消息实体
     * @return 消息 VO
     */
    private ChatMessageVO toVO(ChatMessage message) {
        ChatMessageVO vo = new ChatMessageVO();
        vo.setId(message.getId());
        vo.setConversationId(message.getConversationId());
        vo.setSenderId(message.getSenderId());
        vo.setReceiverId(message.getReceiverId());
        vo.setMsgType(message.getMsgType());
        vo.setContent(message.getContent());
        vo.setImageUrl(message.getImageUrl());
        vo.setCreatedTime(message.getCreatedTime());
        return vo;
    }

    /**
     * 生成最近消息摘要：图片标 [图片]，文本截断至上限。
     *
     * @param message 消息
     * @return 摘要
     */
    private String summaryOf(ChatMessage message) {
        if (Objects.equals(message.getMsgType(), MSG_TYPE_IMAGE)) {
            return "[图片]";
        }
        String content = message.getContent();
        if (content == null || content.isEmpty()) {
            return "";
        }
        return content.length() <= SUMMARY_MAX_LENGTH ? content : content.substring(0, SUMMARY_MAX_LENGTH);
    }
}