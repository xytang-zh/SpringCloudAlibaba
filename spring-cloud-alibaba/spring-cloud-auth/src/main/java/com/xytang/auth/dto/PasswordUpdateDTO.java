package com.xytang.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 修改密码入参。
 */
@Data
@Schema(description = "修改密码参数")
public class PasswordUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "原密码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank
    @Size(min = 8, max = 20, message = "密码长度必须在 8-20 位之间")
    private String oldPassword;

    @Schema(description = "新密码（8-20 位，且大小写字母/数字/特殊符号至少包含三种）",
            requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank
    @Size(min = 8, max = 20, message = "密码长度必须在 8-20 位之间")
    @Pattern(regexp = "^(?:(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)"
            + "|(?=.*[a-z])(?=.*[A-Z])(?=.*[^A-Za-z0-9])"
            + "|(?=.*[a-z])(?=.*\\d)(?=.*[^A-Za-z0-9])"
            + "|(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]))\\S{8,20}$",
            message = "密码需为 8-20 位，且大小写字母、数字、特殊符号至少包含三种")
    private String newPassword;

    @Schema(description = "确认密码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank
    private String confirmPassword;
}
