package com.xytang.common.dubbo;

/**
 * 站内消息通知 RPC 契约：供 comment/article 等服务经 Dubbo 调用 system 通知中心。
 *
 * <p>六类社交事件（评论/回复/点赞/收藏/订阅专栏/关注）产生后，事件方调用本接口
 * 把通知上下文传给 system，由 system 统一落库 + 未读计数。调用方应 try-catch 兜底，
 * 通知失败不得影响主流程。</p>
 */
public interface NotificationRpcService {

    /**
     * 生成一条站内消息通知。
     *
     * @param dto 通知上下文（接收方/触发方/事件类型/目标对象）
     */
    void notify(NotificationRpcDTO dto);
}