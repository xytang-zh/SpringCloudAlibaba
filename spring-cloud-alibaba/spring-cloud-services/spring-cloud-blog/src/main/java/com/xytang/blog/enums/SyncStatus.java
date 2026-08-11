package com.xytang.blog.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * ES 同步任务状态（字符串枚举，映射 blog_es_sync_task.sync_status 列）。
 *
 * <p>列值即 {@code code}（与枚举 name 一致，存 VARCHAR）：{@code PENDING}=待同步（待重试）、
 * {@code SUCCESS}=已同步、{@code FAILED}=同步失败。用 {@code @EnumValue} 标注 code 字段，
 * 使 MyBatis-Plus 自动完成枚举与列值的双向映射；{@code desc} 为中文文本。</p>
 */
public enum SyncStatus {

    /** 待同步（写入/补偿待处理） */
    PENDING("待同步"),
    /** 已同步 */
    SUCCESS("已同步"),
    /** 同步失败 */
    FAILED("同步失败");

    /** 存储于 blog_es_sync_task.sync_status 列的值（与枚举 name 一致，为对外稳定契约） */
    @EnumValue
    private final String code;

    /** 中文文本含义 */
    private final String desc;

    SyncStatus(String desc) {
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