package com.xytang.system.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 用户状态（字符串枚举，映射 system_user.status 列）。
 *
 * <p>列值即 {@code code}（与枚举 name 一致，存 VARCHAR）：{@code TO_BE_ACTIVATED}=待激活、
 * {@code NORMAL}=正常、{@code DISABLE}=禁用、{@code LOCK}=锁定、{@code DELETED}=已删除。
 * 用 {@code @EnumValue} 标注 code 字段，使 MyBatis-Plus 自动完成枚举与列值的双向映射；
 * {@code desc} 为中文文本，供 VO 冗余 {@code statusText} 字段给前端直接展示。
 */
public enum UserStatus {

    /** 待激活（注册后未启用） */
    TO_BE_ACTIVATED("待激活"),
    /** 正常 */
    NORMAL("正常"),
    /** 禁用 */
    DISABLE("禁用"),
    /** 锁定（登录失败超限触发） */
    LOCK("锁定"),
    /** 已删除（软删除语义） */
    DELETED("已删除");

    /** 存储于 system_user.status 列的值（与枚举 name 一致，为对外稳定契约） */
    @EnumValue
    private final String code;

    /** 中文文本含义（前端展示用） */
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