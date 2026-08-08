package com.xytang.system.service;

import com.xytang.common.core.response.PageResult;
import com.xytang.system.dto.ChatMessageSendDTO;
import com.xytang.system.vo.ChatConversationVO;
import com.xytang.system.vo.ChatMessageVO;

import java.util.List;

/**
 * 私信服务：发送（含关注校验与未互关条数限制）、会话列表、消息分页/游标增量、未读清零。
 *
 * <p>关注限制规则（对称）：
 * <ol>
 *   <li>发送方必须先关注接收方，否则拒绝"请先关注对方"；</li>
 *   <li>双方互关后放行，不限条数；</li>
 *   <li>未互关时，发送方对该接收方累计仅可发送 1 条——判定基于会话内历史消息数，
 *       取关重关不重置额度，实现严格防刷。</li>
 * </ol></p>
 */
public interface ChatService {

    /**
     * 发送一条私信（文本或图片）。
     *
     * @param dto      发送入参（接收方/类型/内容）
     * @param senderId 发送方用户 ID
     * @return 消息 VO
     */
    ChatMessageVO send(ChatMessageSendDTO dto, Long senderId);

    /**
     * 查询当前用户的会话列表（按最近消息时间倒序，含对方信息/在线/未读）。
     *
     * @param userId 当前用户 ID
     * @return 会话列表
     */
    List<ChatConversationVO> listConversations(Long userId);

    /**
     * 分页查询会话内历史消息（时间倒序，最新在前，向上滚动加载更早）。
     *
     * @param conversationId 会话 ID
     * @param userId         当前用户 ID（校验会话归属）
     * @param page           页码
     * @param size           每页条数
     * @return 消息分页结果
     */
    PageResult<ChatMessageVO> pageMessages(Long conversationId, Long userId, int page, int size);

    /**
     * 游标增量拉取（断线重连补拉）：返回 afterId 之后新增的消息，保证不丢不重。
     *
     * @param conversationId 会话 ID
     * @param userId         当前用户 ID（校验会话归属）
     * @param afterId        上次拉取到的最大消息 ID（游标）
     * @return 增量消息列表（按 ID 升序）
     */
    List<ChatMessageVO> pullIncrement(Long conversationId, Long userId, Long afterId);

    /**
     * 打开会话后清零当前用户的该会话未读。
     *
     * @param conversationId 会话 ID
     * @param userId         当前用户 ID
     */
    void markRead(Long conversationId, Long userId);
}