package com.xytang.system.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;

/**
 * 监控告警状态（映射 system_monitor_alert.status 列）。
 *
 * <p>列值即 {@code code}（与枚举 name 一致，存 VARCHAR）：{@code ACTIVE}=告警中、{@code RECOVERED}=已恢复。
 * 用 {@code @EnumValue} 标注 code 字段，使 MyBatis-Plus 自动完成枚举与列值的双向映射；
 * {@code desc} 为中文文本，供 VO 冗余 {@code statusText} 字段给前端直接展示。
 */
public enum AlertStatus {

    /** 告警中（指标超阈值） */
    ACTIVE("告警中"),
    /** 已恢复（指标回落） */
    RECOVERED("已恢复");

    /** 存储于 system_monitor_alert.status 列的值（与枚举 name 一致，为对外稳定契约） */
    @EnumValue
    private final String code;

    /** 中文文本含义（前端展示用） */
    private final String desc;

    AlertStatus(String desc) {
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