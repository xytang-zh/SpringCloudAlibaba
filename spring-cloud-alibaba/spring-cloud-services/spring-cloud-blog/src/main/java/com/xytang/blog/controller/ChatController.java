package com.xytang.blog.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.xytang.common.core.response.R;
import com.xytang.blog.dto.ChatMessageSendDTO;
import com.xytang.blog.service.ChatService;
import com.xytang.blog.vo.ChatConversationVO;
import com.xytang.blog.vo.ChatMessageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 私信控制器（/api/blog/chats，需登录）。
 *
 * <p>随私信模块迁入 blog 服务，路径由 /api/system/chats 变更为 /api/blog/chats；
 * 发送/会话列表/历史分页/游标增量/未读清零；会话与消息均校验归属当前登录用户。</p>
 */
@Tag(name = "私信")
@RestController
@RequestMapping("/chats")
@RequiredArgsConstructor
@Validated
public class ChatController {

    private final ChatService chatService;

    /**
     * 发送一条私信（文本或图片；关注关系与条数限制由服务端校验）。
     *
     * @param dto 发送入参
     * @return 消息 VO
     */
    @Operation(summary = "发送私信")
    @PostMapping("/messages")
    @SaCheckLogin
    public R<ChatMessageVO> send(@Valid @RequestBody ChatMessageSendDTO dto) {
        return R.ok(chatService.send(dto, StpUtil.getLoginIdAsLong()));
    }

    /**
     * 会话列表（最近消息倒序，含对方信息/在线/未读）。
     *
     * @return 会话列表
     */
    @Operation(summary = "会话列表")
    @GetMapping("/conversations")
    @SaCheckLogin
    public R<List<ChatConversationVO>> conversations() {
        return R.ok(chatService.listConversations(StpUtil.getLoginIdAsLong()));
    }

    /**
     * 会话内消息查询：传 {@code afterId} 走游标增量拉取（断线补拉），否则按 page/size 分页（倒序）。
     *
     * @param id   会话 ID
     * @param page 页码（分页模式，从 1 开始）
     * @param size 每页条数（分页模式）
     * @param afterId 游标（增量模式：上次拉到的最大消息 ID）
     * @return 分页结果或增量列表
     */
    @Operation(summary = "会话内消息（分页或游标增量）")
    @GetMapping("/conversations/{id}/messages")
    @SaCheckLogin
    public R<Object> messages(@PathVariable Long id,
                              @RequestParam(defaultValue = "1") @Min(1) Integer page,
                              @RequestParam(defaultValue = "20") @Min(1) Integer size,
                              @RequestParam(required = false) Long afterId) {
        Long userId = StpUtil.getLoginIdAsLong();
        if (afterId != null) {
            return R.ok(chatService.pullIncrement(id, userId, afterId));
        }
        return R.ok(chatService.pageMessages(id, userId, page, size));
    }

    /**
     * 打开会话后清零当前用户在该会话的未读。
     *
     * @param id 会话 ID
     * @return 空响应
     */
    @Operation(summary = "会话未读清零")
    @PatchMapping("/conversations/{id}/read")
    @SaCheckLogin
    public R<Void> markRead(@PathVariable Long id) {
        chatService.markRead(id, StpUtil.getLoginIdAsLong());
        return R.ok();
    }
}