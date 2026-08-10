package com.xytang.system.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 菜单类型（字符串枚举，映射 system_menu.menu_type 列）。
 *
 * <p>列值即枚举 name：{@code DIRECTORY}=目录（仅分组展示，点击不跳转）、
 * {@code MENU}=菜单（承载路由跳转）、{@code BUTTON}=按钮（权限点，不参与菜单渲染与路由注册）。
 * 用 {@code @EnumValue} 标注 code 字段，使 MyBatis-Plus 自动完成枚举与列值的双向映射。
 */
public enum MenuType {

    /** 目录：仅作分组节点，点击不触发任何跳转 */
    DIRECTORY("DIRECTORY"),
    /** 菜单：承载路由跳转（path 指向 /home/* 页面） */
    MENU("MENU"),
    /** 按钮：权限点（perms），参与接口级权限校验，不渲染为菜单项 */
    BUTTON("BUTTON");

    /** 存储于 system_menu.menu_type 列的值（与枚举 name 一致） */
    @EnumValue
    private final String code;

    MenuType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}