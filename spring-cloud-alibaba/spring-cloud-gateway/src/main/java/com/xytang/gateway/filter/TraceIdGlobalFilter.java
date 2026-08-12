package com.xytang.gateway.filter;

import com.xytang.common.core.constant.HeaderConstants;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * 网关全链路追踪 ID 全局过滤器。
 *
 * <p>职责：
 * <ol>
 *   <li>从 {@code X-Trace-Id} 请求头读取 traceId，缺失则生成无横线 UUID</li>
 *   <li>将 traceId 写入 exchange attribute，供后续过滤器复用</li>
 *   <li>请求头透传 traceId 到下游服务；响应头回写 traceId 供前端/运维关联</li>
 *   <li>写入 MDC 供日志框架关联，订阅侧通过 reactor Context 传递，
 *       {@code doFinally} 中保证清理</li>
 * </ol>
 *
 * <p>顺序：{@code Ordered.HIGHEST_PRECEDENCE + 10}，位于
 * {@link PathSanitizerGlobalFilter} 之后、{@link RequestLogGlobalFilter} 之前，
 * 确保请求日志能拿到已生成的 traceId。
 */
@Slf4j
@Component
public class TraceIdGlobalFilter implements GlobalFilter, Ordered {

    public static final String TRACE_ID_ATTR = "gateway.traceId";

    private static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String traceId = exchange.getRequest().getHeaders().getFirst(HeaderConstants.X_TRACE_ID);
        if (!StringUtils.hasText(traceId)) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        final String tid = traceId;
        exchange.getAttributes().put(TRACE_ID_ATTR, tid);
        MDC.put("traceId", tid);
        ServerHttpRequest mutatedReq = exchange.getRequest().mutate()
                .header(HeaderConstants.X_TRACE_ID, tid)
                .build();
        ServerWebExchange mutatedExchange = exchange.mutate().request(mutatedReq).build();
        mutatedExchange.getResponse().getHeaders().add(HeaderConstants.X_TRACE_ID, tid);
        return chain.filter(mutatedExchange)
                .doFinally(signal -> MDC.remove("traceId"));
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
