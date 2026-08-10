package com.xytang.common.mongo.document;

import lombok.Data;
import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.IndexDirection;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 操作日志文档（spring-cloud-common.common_operation_log）。
 *
 * <p>字段对齐 {@code script/sql/mongodb/01-init-collections.js} 与
 * {@code openspec/specs/mongodb-collections/spec.md} 的 operation_log 契约：
 * 操作人、模块/动作、请求与参数摘要（敏感字段脱敏）、结果、耗时、IP、时间戳。</p>
 *
 * <p>{@code id} 为 MongoDB 自动生成的 {@code _id}，归档任务读取它作为冷表 {@code mongo_id} 幂等键。</p>
 */
@Data
@Document(collection = "common_operation_log")
public class OperationLogDoc implements Serializable {

    private static final long serialVersionUID = 1L;

    /** MongoDB 文档主键（写入时自动生成，归档时作为冷表 mongo_id） */
    @Id
    private ObjectId id;

    /** 链路追踪 ID（网关生成，X-Trace-Id 透传） */
    private String traceId;

    /** 操作人 ID（X-Login-Id） */
    private Long userId;

    /** 操作人用户名 */
    private String username;

    /** 所属模块（如 system/user） */
    private String module;

    /** 动作描述（如 新增/删除） */
    private String action;

    /** HTTP 方法（GET/POST/...） */
    private String requestMethod;

    /** 请求 URI */
    private String requestUri;

    /** 参数摘要（敏感字段已脱敏，JSON 字符串） */
    private String params;

    /** 结果消息（成功/失败原因摘要） */
    private String resultMsg;

    /** 耗时（毫秒） */
    private Long costMs;

    /** 来源 IP */
    private String ip;

    /** 创建时间（建索引支持按时间检索） */
    @Indexed(name = "idx_create_time", direction = IndexDirection.ASCENDING)
    private LocalDateTime createTime;
}