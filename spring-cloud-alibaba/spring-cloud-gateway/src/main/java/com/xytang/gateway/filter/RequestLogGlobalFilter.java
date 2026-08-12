package com.xytang.gateway.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

/**
 * 网关请求日志全局过滤器。
 *
 * <p>职责：
 * <ol>
 *   <li>记录 {@code method / path / remoteIp / traceId / status / durationMs / bytes}
 *       共 7 个关键字段</li>
 *   <li>2xx / 3xx 使用 INFO 级别；4xx / 5xx 使用 WARN 级别便于告警聚合</li>
 *   <li>使用 {@code System.nanoTime()} 记录开始时间，在 {@code doFinally} 中计算耗时，
 *       覆盖下游调用全程</li>
 * </ol>
 *
 * <p>顺序：{@code Ordered.HIGHEST_PRECEDENCE + 100}，位于
 * {@link TraceIdGlobalFilter} 之后，保证能从 exchange attribute 读取 traceId。
 */
@Slf4j
@Component
public class RequestLogGlobalFilter implements GlobalFilter, Ordered {

    private static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 100;

    private static final String UNKNOWN_TRACE = "unknown";

    private static final String UNKNOWN_IP = "unknown";

    private static final long NANOS_PER_MS = 1_000_000L;

    private static final int HTTP_WARN_THRESHOLD = 400;

    private static final long BYTES_FALLBACK = 0L;

    private static final int STATUS_FALLBACK = 0;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startNanos = System.nanoTime();
        String traceId = resolveTraceId(exchange);
        ServerHttpRequest req = exchange.getRequest();
        String method = req.getMethod().name();
        String path = req.getURI().getPath();
        String remoteIp = resolveRemoteIp(req);
        return chain.filter(exchange)
                .doFinally(signal -> logAfterComplete(
                        startNanos, traceId, method, path, remoteIp, exchange));
    }

    private void logAfterComplete(long startNanos, String traceId,
                                  String method, String path, String remoteIp,
                                  ServerWebExchange exchange) {
        long durationMs = (System.nanoTime() - startNanos) / NANOS_PER_MS;
        HttpStatusCode status = exchange.getResponse().getStatusCode();
        long contentLength = exchange.getResponse().getHeaders().getContentLength();
        long bytes = contentLength >= 0 ? contentLength : BYTES_FALLBACK;
        int statusCode = status != null ? status.value() : STATUS_FALLBACK;
        String logMsg = buildLogMessage(
                method, path, remoteIp, traceId, statusCode, durationMs, bytes);
        if (statusCode >= HTTP_WARN_THRESHOLD) {
            log.warn(logMsg);
        } else {
            log.info(logMsg);
        }
    }

    private String buildLogMessage(String method, String path, String remoteIp,
                                   String traceId, int statusCode,
                                   long durationMs, long bytes) {
        return String.format(
                "[Gateway] method=%s path=%s remoteIp=%s traceId=%s "
                        + "status=%d durationMs=%d bytes=%d",
                method, path, remoteIp, traceId, statusCode, durationMs, bytes);
    }

    private String resolveTraceId(ServerWebExchange exchange) {
        Object attr = exchange.getAttribute(TraceIdGlobalFilter.TRACE_ID_ATTR);
        if (attr instanceof String s && StringUtils.hasText(s)) {
            return s;
        }
        String header = exchange.getRequest().getHeaders()
                .getFirst(com.xytang.common.core.constant.HeaderConstants.X_TRACE_ID);
        return StringUtils.hasText(header) ? header : UNKNOWN_TRACE;
    }

    private String resolveRemoteIp(ServerHttpRequest req) {
        InetSocketAddress remote = req.getRemoteAddress();
        if (remote != null && remote.getAddress() != null) {
            return remote.getAddress().getHostAddress();
        }
        return UNKNOWN_IP;
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
