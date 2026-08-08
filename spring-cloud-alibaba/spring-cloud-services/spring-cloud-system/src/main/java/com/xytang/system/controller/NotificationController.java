package com.xytang.system.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.xytang.common.core.response.PageResult;
import com.xytang.common.core.response.R;
import com.xytang.system.service.NotificationService;
import com.xytang.system.vo.MessageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站内消息通知控制器（/api/system/messages，需登录）。
 *
 * <p>消息列表/未读数/单条已读/全部已读；所有操作均以当前登录用户为接收方，越权返回 403。</p>
 */
@Tag(name = "站内消息通知")
@RestController
@RequestMapping("/messages")
@RequiredArgsConstructor
@Validated
public class NotificationController {

    private final NotificationService notificationService;

    /**
     * 消息列表分页（时间倒序，未读高亮由 isRead 字段驱动）。
     *
     * @param page 页码，从 1 开始
     * @param size 每页条数
     * @return 消息分页结果
     */
    @Operation(summary = "消息列表（分页，倒序）")
    @GetMapping
    @SaCheckLogin
    public R<PageResult<MessageVO>> page(@RequestParam(defaultValue = "1") @Min(1) Integer page,
                                     @RequestParam(defaultValue = "10") @Min(1) Integer size) {
        return R.ok(notificationService.pageMessages(StpUtil.getLoginIdAsLong(), page, size));
    }

    /**
     * 未读消息数（导航栏红点）。
     *
     * @return 未读数
     */
    @Operation(summary = "未读消息数")
    @GetMapping("/unread-count")
    @SaCheckLogin
    public R<Long> unreadCount() {
        return R.ok(notificationService.getUnreadCount(StpUtil.getLoginIdAsLong()));
    }

    /**
     * 标记单条消息已读（幂等）。
     *
     * @param id 消息 ID
     * @return 空响应
     */
    @Operation(summary = "标记单条已读")
    @PatchMapping("/{id}/read")
    @SaCheckLogin
    public R<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(StpUtil.getLoginIdAsLong(), id);
        return R.ok();
    }

    /**
     * 一键全部已读（未读数清零）。
     *
     * @return 空响应
     */
    @Operation(summary = "全部已读")
    @PatchMapping("/read-all")
    @SaCheckLogin
    public R<Void> markAllRead() {
        notificationService.markAllRead(StpUtil.getLoginIdAsLong());
        return R.ok();
    }
}