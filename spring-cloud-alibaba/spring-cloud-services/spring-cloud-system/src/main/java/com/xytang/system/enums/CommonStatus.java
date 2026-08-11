package com.xytang.system.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 通用启用/禁用状态（映射 system_role.status、system_menu.status 等简单两态列）。
 *
 * <p>列值即 {@code code}（与枚举 name 一致，存 VARCHAR）：{@code NORMAL}=正常、{@code DISABLE}=禁用。
 * 用 {@code @EnumValue} 标注 code 字段，使 MyBatis-Plus 自动完成枚举与列值的双向映射；
 * {@code desc} 为中文文本，供 VO 冗余 {@code statusText} 字段给前端直接展示。
 */
public enum CommonStatus {

    /** 正常 */
    NORMAL("正常"),
    /** 禁用 */
    DISABLE("禁用");

    /** 存储于数据库列的值（与枚举 name 一致，为对外稳定契约） */
    @EnumValue
    private final String code;

    /** 中文文本含义（前端展示用） */
    private final String desc;

    CommonStatus(String desc) {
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