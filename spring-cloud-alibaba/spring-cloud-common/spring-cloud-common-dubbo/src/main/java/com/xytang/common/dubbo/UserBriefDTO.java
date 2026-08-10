package com.xytang.common.dubbo;

import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用户简要信息 RPC 出参（跨服务：blog 社交/私信 → system 用户表）。
 *
 * <p>承载会话列表/消息/关注列表展示所需的昵称、头像、用户名与简介，避免透传密码等敏感字段；
 * 雪花 ID 在 RPC 参数与返回值中保持 Long 原始类型（对齐 dubbo-rpc 契约）。</p>
 */
@Data
public class UserBriefDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 用户 ID（雪花 ID） */
    private Long id;

    /** 登录账号 */
    private String username;

    /** 昵称 */
    private String nickname;

    /** 头像 URL */
    private String avatar;

    /** 个人简介 */
    private String bio;
}