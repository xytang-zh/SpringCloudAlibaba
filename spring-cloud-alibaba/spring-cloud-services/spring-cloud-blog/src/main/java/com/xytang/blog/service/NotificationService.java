package com.xytang.blog.service;

import com.xytang.common.core.response.PageResult;
import com.xytang.common.dubbo.NotificationRpcDTO;
import com.xytang.blog.vo.MessageVO;

/**
 * 站内消息通知服务：六类社交事件落库 + 未读计数（Redis）+ 消息列表/已读操作。
 *
 * <p>事件类型与目标类型常量统一引用 {@link NotificationRpcDTO}（跨服务单一来源），
 * 评论/点赞等事件产生方用 DTO 传入，本服务不感知事件来源，统一按 DTO 落库；
 * 触发方昵称/头像经 system 服务 Dubbo 获取。</p>
 */
public interface NotificationService {

    /** 事件类型：评论我的文章 */
    String EVENT_COMMENT = NotificationRpcDTO.EVENT_COMMENT;
    /** 事件类型：回复我的评论 */
    String EVENT_REPLY = NotificationRpcDTO.EVENT_REPLY;
    /** 事件类型：点赞我的文章 */
    String EVENT_LIKE = NotificationRpcDTO.EVENT_LIKE;
    /** 事件类型：收藏我的文章 */
    String EVENT_FAVORITE = NotificationRpcDTO.EVENT_FAVORITE;
    /** 事件类型：订阅我的专栏 */
    String EVENT_SUBSCRIBE_COLUMN = NotificationRpcDTO.EVENT_SUBSCRIBE_COLUMN;
    /** 事件类型：有人关注我 */
    String EVENT_FOLLOW = NotificationRpcDTO.EVENT_FOLLOW;

    /** 目标类型：文章 */
    String TARGET_ARTICLE = NotificationRpcDTO.TARGET_ARTICLE;
    /** 目标类型：专栏 */
    String TARGET_COLUMN = NotificationRpcDTO.TARGET_COLUMN;
    /** 目标类型：用户 */
    String TARGET_USER = NotificationRpcDTO.TARGET_USER;

    /**
     * 生成一条站内消息通知（写库 + Redis 未读 INCR）。
     * <p>由事件产生方（评论/点赞等）在业务成功后调用；通知失败不得影响主流程，
     * 调用方应 try-catch 兜底。</p>
     *
     * @param dto 通知上下文
     */
    void notify(NotificationRpcDTO dto);

    /**
     * 查询某用户未读消息数（Redis 优先，缺失时 DB 回源）。
     *
     * @param userId 用户 ID
     * @return 未读数
     */
    long getUnreadCount(Long userId);

    /**
     * 分页查询某用户的消息列表（时间倒序，含触发方昵称/头像）。
     *
     * @param userId 用户 ID
     * @param page   页码
     * @param size   每页条数
     * @return 消息分页结果
     */
    PageResult<MessageVO> pageMessages(Long userId, int page, int size);

    /**
     * 标记单条消息已读（幂等，仅允许操作属于本人的消息）。
     *
     * @param userId    当前登录用户 ID
     * @param messageId 消息 ID
     */
    void markRead(Long userId, Long messageId);

    /**
     * 一键全部已读（未读数清零）。
     *
     * @param userId 当前登录用户 ID
     */
    void markAllRead(Long userId);
}