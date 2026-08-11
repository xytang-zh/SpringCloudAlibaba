package com.xytang.system.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 菜单可见性（映射 system_menu.visible 列）。
 *
 * <p>列值即 {@code code}（与枚举 name 一致，存 VARCHAR）：{@code SHOW}=显示、{@code HIDE}=隐藏。
 * 用 {@code @EnumValue} 标注 code 字段，使 MyBatis-Plus 自动完成枚举与列值的双向映射；
 * {@code desc} 为中文文本，供 VO 冗余 {@code visibleText} 字段给前端直接展示。
 */
public enum MenuVisible {

    /** 显示 */
    SHOW("显示"),
    /** 隐藏 */
    HIDE("隐藏");

    /** 存储于 system_menu.visible 列的值（与枚举 name 一致，为对外稳定契约） */
    @EnumValue
    private final String code;

    /** 中文文本含义（前端展示用） */
    private final String desc;

    MenuVisible(String desc) {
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