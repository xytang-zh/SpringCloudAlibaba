package com.xytang.system.rpc;

import com.xytang.common.dubbo.NotificationRpcDTO;
import com.xytang.common.dubbo.NotificationRpcService;
import com.xytang.system.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

/**
 * 站内消息通知 RPC 提供者：对 comment/article 等服务暴露通知写入。
 *
 * <p>事件产生方（评论/回复/点赞/收藏/订阅/关注）成功落库后经 Dubbo 调用本接口，
 * system 统一写 t_message + Redis 未读计数。调用方应 try-catch 兜底，通知失败不影响主流程。</p>
 */
@DubboService
@RequiredArgsConstructor
public class NotificationRpcServiceImpl implements NotificationRpcService {

    private final NotificationService notificationService;

    /**
     * 生成一条站内消息通知。
     *
     * @param dto 通知上下文（接收方/触发方/事件类型/目标对象）
     */
    @Override
    public void notify(NotificationRpcDTO dto) {
        notificationService.notify(dto);
    }
}