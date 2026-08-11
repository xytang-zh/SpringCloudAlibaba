package com.xytang.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户出参。
 */
@Data
@Builder
@Schema(description = "用户视图对象（敏感字段已脱敏）")
public class UserVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "用户 ID")
    private Long id;

    @Schema(description = "登录账号")
    private String username;

    @Schema(description = "昵称")
    private String nickname;

    @Schema(description = "邮箱（脱敏：x****@example.com）")
    private String email;

    @Schema(description = "手机号（脱敏：138****8888）")
    private String phone;

    @Schema(description = "头像 URL")
    private String avatar;

    @Schema(description = "个人简介")
    private String bio;

    @Schema(description = "关注数")
    private Long followCount;

    @Schema(description = "粉丝数")
    private Long followerCount;

    @Schema(description = "角色 ID（单角色，逻辑引用 system_role.id）")
    private Long roleId;

    @Schema(description = "角色码（如 super_admin/admin/user）")
    private String roleCode;

    @Schema(description = "状态（字符码：TO_BE_ACTIVATED/NORMAL/DISABLE/LOCK/DELETED）")
    private String status;

    @Schema(description = "状态文本（如：待激活/正常/禁用）")
    private String statusText;

    @Schema(description = "角色码列表（单角色场景仅含一个角色码，兼容旧前端）")
    private List<String> roles;

    @Schema(description = "最后登录时间")
    private LocalDateTime lastLoginTime;

    @Schema(description = "最后登录 IP")
    private String lastLoginIp;

    @Schema(description = "登录失败计数（登录风控累计）")
    private Integer failCount;

    @Schema(description = "锁定截止时间（null 表示未锁定）")
    private LocalDateTime lockUntil;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
