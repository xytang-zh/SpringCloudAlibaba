package com.xytang.gateway.filter;

import com.xytang.common.core.constant.HeaderConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;

/**
 * 网关路径规范化全局过滤器。
 *
 * <p>职责：
 * <ol>
 *   <li>使用 {@link URI#normalize()} 规范化请求路径（合并 {@code //}、去除 {@code ./}、
 *       正确回退 {@code ../}），防止路径穿越绕过白名单</li>
 *   <li>将网关原始路径（规范化后）通过 {@code X-Gateway-Path} 请求头透传到下游服务</li>
 *   <li>若路径与原值不同，重新 mutate request，后续所有过滤器使用规范化路径</li>
 * </ol>
 *
 * <p>顺序：{@code Ordered.HIGHEST_PRECEDENCE + 5}，所有全局过滤器中最早执行，
 * 确保路径规范化先于 traceId 生成、请求日志记录与鉴权校验。
 */
@Slf4j
@Component
public class PathSanitizerGlobalFilter implements GlobalFilter, Ordered {

    private static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 5;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String rawPath = exchange.getRequest().getURI().getRawPath();
        String gatewayPath = rawPath;
        if (StringUtils.hasText(rawPath)) {
            URI normalizedUri = URI.create(rawPath).normalize();
            String normalized = normalizedUri.getPath();
            if (normalized != null && !normalized.equals(rawPath)) {
                gatewayPath = normalized;
                ServerHttpRequest mutatedReq = exchange.getRequest().mutate()
                        .path(normalized)
                        .header(HeaderConstants.X_GATEWAY_PATH, gatewayPath)
                        .build();
                return chain.filter(exchange.mutate().request(mutatedReq).build());
            }
        }
        ServerHttpRequest mutatedReq = exchange.getRequest().mutate()
                .header(HeaderConstants.X_GATEWAY_PATH, gatewayPath)
                .build();
        return chain.filter(exchange.mutate().request(mutatedReq).build());
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
