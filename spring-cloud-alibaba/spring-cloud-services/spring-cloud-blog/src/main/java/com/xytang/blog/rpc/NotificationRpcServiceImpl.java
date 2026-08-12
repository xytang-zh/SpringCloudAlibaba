package com.xytang.blog.rpc;

import com.xytang.blog.service.NotificationService;
import com.xytang.common.core.constant.DubboConstant;
import com.xytang.common.dubbo.NotificationRpcDTO;
import com.xytang.common.dubbo.NotificationRpcService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

/**
 * 站内消息通知 RPC 提供者：对事件产生方暴露通知写入。
 *
 * <p>事件产生方（评论/回复/点赞/收藏/订阅/关注）成功落库后经本接口写入 blog_message
 * + Redis 未读计数（本服务本地实现，随社交模块迁入 blog）。调用方应 try-catch 兜底，
 * 通知失败不影响主流程。</p>
 */
@DubboService(version = DubboConstant.V1)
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