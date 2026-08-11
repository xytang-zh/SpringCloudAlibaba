package com.xytang.auth.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 用户状态（只读 system_user.status 的认证判断用枚举）。
 *
 * <p>code 与枚举 name 一致（VARCHAR 字符码），对齐 {@code spring-cloud-system} 的
 * {@code UserStatus} 存库值；auth 服务不依赖 system 模块，故本服务自建一份避免跨服务枚举耦合。
 * 登录仅需判断 {@link #NORMAL} 是否允许，其余状态（待激活/禁用/锁定/已删除）一律拒绝登录。
 * 用 {@code @EnumValue} 标注 code 字段，使 MyBatis-Plus 自动完成与 system_user.status 列的双向映射。</p>
 */
public enum UserStatus {

    /** 待激活 */
    TO_BE_ACTIVATED("待激活"),
    /** 正常（允许登录） */
    NORMAL("正常"),
    /** 禁用 */
    DISABLE("禁用"),
    /** 锁定 */
    LOCK("锁定"),
    /** 已删除 */
    DELETED("已删除");

    /** 存储于 system_user.status 列的值（与枚举 name 一致，为对外稳定契约） */
    @EnumValue
    private final String code;

    /** 中文文本含义 */
    private final String desc;

    UserStatus(String desc) {
        this.code = name();
        this.desc = desc;
    }

    public String getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }
}