package com.xytang.auth.controller.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 枚举元数据项（供前端下拉框/筛选动态渲染，形状对齐 system 侧 {@code EnumMetaVO}）。
 */
@Data
@Builder
@Schema(description = "枚举元数据项")
public class EnumMetaVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 枚举类型标识（如 userStatus/loginType） */
    @Schema(description = "枚举类型标识")
    private String type;

    /** 字符码（与后端枚举 name 一致） */
    @Schema(description = "字符码")
    private String code;

    /** 中文文本 */
    @Schema(description = "中文文本")
    private String label;
}