package com.xytang.common.core.constant;

/**
 * HTTP Header 常量（对齐 common-patterns.md §6 + gateway CLAUDE.md §6）
 */
public final class HeaderConstants {

    private HeaderConstants() {
    }

    /** 认证令牌头（格式 Bearer {token}，网关解析后透传 X-Login-Id） */
    public static final String AUTHORIZATION = "Authorization";
    /** Bearer 令牌前缀 */
    public static final String BEARER_PREFIX = "Bearer ";

    /** 网关 → 下游：当前登录用户 ID（网关鉴权后写入，下游直接读，不透传原始 Token） */
    public static final String X_LOGIN_ID = "X-Login-Id";
    /** 兼容旧用的 Token 头（遗留，新代码用 Authorization） */
    public static final String X_TOKEN = "X-Token";
    /** 全链路追踪 ID（UUID，网关生成） */
    public static final String X_TRACE_ID = "X-Trace-Id";
    /** 网关 → 下游：原始请求路径（改写后恢复用） */
    public static final String X_GATEWAY_PATH = "X-Gateway-Path";
    /** API 版本头（替代 URI 中的 /v1/） */
    public static final String X_API_VERSION = "X-API-Version";
    /** 多租户标识头（预留） */
    public static final String X_TENANT_ID = "X-Tenant-Id";
    /** 幂等请求 Key 头（防重提交，预留） */
    public static final String X_IDEMPOTENCY_KEY = "X-Idempotency-Key";

    /** 限流退避响应头（429 时返回重试等待秒数） */
    public static final String RETRY_AFTER = "Retry-After";
}
