package com.xytang.blog.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 文章状态（字符串枚举，映射 blog_article.status 列）。
 *
 * <p>列值即 {@code code}（与枚举 name 一致，存 VARCHAR）：{@code DRAFT}=草稿（仅作者可见）、
 * {@code PENDING}=待审核、{@code PUBLISHED}=已发布（游客可见）、{@code REJECTED}=已驳回。
 * 用 {@code @EnumValue} 标注 code 字段，使 MyBatis-Plus 自动完成枚举与列值的双向映射；
 * {@code desc} 为中文文本，供 VO 冗余 {@code statusText} 字段给前端直接展示。</p>
 */
public enum ArticleStatus {

    /** 草稿（仅作者可见） */
    DRAFT("草稿"),
    /** 待审核 */
    PENDING("待审核"),
    /** 已发布（游客可见） */
    PUBLISHED("已发布"),
    /** 已驳回 */
    REJECTED("已驳回");

    /** 存储于 blog_article.status 列的值（与枚举 name 一致，为对外稳定契约） */
    @EnumValue
    private final String code;

    /** 中文文本含义（前端展示用） */
    private final String desc;

    ArticleStatus(String desc) {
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