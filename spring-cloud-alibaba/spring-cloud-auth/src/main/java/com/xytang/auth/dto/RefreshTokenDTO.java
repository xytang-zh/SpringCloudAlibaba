package com.xytang.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * Refresh Token 入参：刷新访问令牌。
 *
 * <p>安全约束：refreshToken 为一次性消费令牌，刷新成功后将签发全新的
 * accessToken + refreshToken（Rotate 策略），旧 refreshToken 立即失效。
 */
@Data
@Schema(description = "Refresh Token 刷新参数")
public class RefreshTokenDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "登录时返回的 refreshToken（64 位随机字符串，7 天有效，一次性消费）",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "refreshToken 不能为空")
    @Size(min = 32, max = 128, message = "refreshToken 长度非法")
    private String refreshToken;
}
