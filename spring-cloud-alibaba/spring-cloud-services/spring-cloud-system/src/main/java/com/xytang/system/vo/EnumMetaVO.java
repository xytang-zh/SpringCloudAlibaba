package com.xytang.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;

/**
 * 枚举元数据项（供前端下拉框/筛选动态渲染，如状态筛选）。
 */
@Data
@Builder
@Schema(description = "枚举元数据项")
public class EnumMetaVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 枚举类型标识（如 UserStatus/CommonStatus/MenuVisible/AlertStatus） */
    @Schema(description = "枚举类型标识")
    private String type;

    /** 存库字符码（与后端枚举 code 一致） */
    @Schema(description = "字符码")
    private String code;

    /** 中文文本（与后端枚举 desc 一致） */
    @Schema(description = "中文文本")
    private String label;
}