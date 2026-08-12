package com.xytang.blog.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.xytang.blog.service.NotificationSseRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 站内消息未读数 SSE 推送控制器（下游路径 /notifications/stream，网关前 /api/blog/notifications/stream，需登录）。
 *
 * <p>前端 EventSource 建立长连接后，服务端在通知创建时推送
 * {@code notification:unread-count} 事件驱动顶栏红点实时更新；
 * 连接注册/心跳/清理逻辑封装在 {@link NotificationSseRegistry}。</p>
 *
 * <p>说明：未并入 {@link NotificationController}（其类级路径为 /messages），
 * 独立路径 /notifications 保证对外契约 /api/blog/notifications/stream 与前端一致。</p>
 */
@Tag(name = "站内消息通知")
@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationSseController {

    private final NotificationSseRegistry notificationSseRegistry;

    /**
     * 未读数实时推送流（SSE）：为当前登录用户注册长连接并返回。
     *
     * @return SSE 事件流（1 小时超时，30s 心跳 comment）
     */
    @Operation(summary = "未读数 SSE 推送流（实时红点）")
    @GetMapping("/stream")
    @SaCheckLogin
    public SseEmitter stream() {
        return notificationSseRegistry.register(StpUtil.getLoginIdAsLong());
    }
}