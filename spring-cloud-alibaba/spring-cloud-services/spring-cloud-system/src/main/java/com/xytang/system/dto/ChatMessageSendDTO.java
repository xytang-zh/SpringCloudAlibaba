package com.xytang.system.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 私信发送入参 DTO。
 *
 * <p>文本与图片二选一：msgType=1 时 content 必填；msgType=2 时 imageUrl 必填。
 * 关注关系与条数限制由服务端校验，前端不可绕过。</p>
 */
@Data
@Schema(description = "私信发送入参")
public class ChatMessageSendDTO {

    /** 接收方用户 ID */
    @NotNull(message = "接收方不能为空")
    @Schema(description = "接收方用户 ID")
    private Long receiverId;

    /** 消息类型：1=文本 2=图片 */
    @NotNull(message = "消息类型不能为空")
    @Schema(description = "消息类型：1=文本 2=图片")
    private Integer msgType;

    /** 文本内容（msg_type=1 必填） */
    @Size(max = 2000, message = "私信文本不能超过 2000 字符")
    @Schema(description = "文本内容（msg_type=1 必填）")
    private String content;

    /** 图片 URL（msg_type=2 必填，MinIO 上传后返回） */
    @Schema(description = "图片 URL（msg_type=2 必填）")
    private String imageUrl;
}