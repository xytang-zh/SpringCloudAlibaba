package com.xytang.system.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 操作日志冷表查询出参（按月归档的审计数据）。
 */
@Data
@Builder
@Schema(description = "操作日志冷表数据（按月归档）")
public class OperationLogArchiveVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "MongoDB 源文档 _id（幂等键）")
    private String mongoId;

    @Schema(description = "链路追踪 ID")
    private String traceId;

    @Schema(description = "操作人 ID")
    private Long userId;

    @Schema(description = "操作人用户名")
    private String username;

    @Schema(description = "所属模块")
    private String module;

    @Schema(description = "动作描述")
    private String action;

    @Schema(description = "HTTP 方法")
    private String requestMethod;

    @Schema(description = "请求 URI")
    private String requestUri;

    @Schema(description = "参数摘要（已脱敏）")
    private String params;

    @Schema(description = "结果消息")
    private String resultMsg;

    @Schema(description = "耗时（毫秒）")
    private Long costMs;

    @Schema(description = "来源 IP")
    private String ip;

    @Schema(description = "操作时间")
    private LocalDateTime createTime;
}