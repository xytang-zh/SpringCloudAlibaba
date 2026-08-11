package com.xytang.blog.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 评论状态（字符串枚举，映射 PG blog_comment.status 列）。
 *
 * <p>列值即 {@code code}（与枚举 name 一致，存 VARCHAR）：{@code PENDING}=待审核、
 * {@code APPROVED}=已审核（对外可见，创建即生效，无审核环节）、{@code REJECTED}=已驳回、
 * {@code DELETED}=已删除。用 {@code @EnumValue} 标注 code 字段，使 MyBatis-Plus 自动完成
 * 枚举与列值的双向映射；{@code desc} 为中文文本，供 VO 冗余 {@code statusText} 字段给前端直接展示。</p>
 */
public enum CommentStatus {

    /** 待审核 */
    PENDING("待审核"),
    /** 已审核（对外可见，创建即生效） */
    APPROVED("已审核"),
    /** 已驳回 */
    REJECTED("已驳回"),
    /** 已删除（软删处置） */
    DELETED("已删除");

    /** 存储于 blog_comment.status 列的值（与枚举 name 一致，为对外稳定契约） */
    @EnumValue
    private final String code;

    /** 中文文本含义（前端展示用） */
    private final String desc;

    CommentStatus(String desc) {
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