package com.xytang.gateway.config;

import com.xytang.common.core.constant.HeaderConstants;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

/**
 * 网关限流 Key 解析器：登录用户按 {@code X-Login-Id}（用户维度），游客按客户端 IP（IP 维度）。
 *
 * <p>被路由过滤器 {@code RequestRateLimiter} 的 {@code key-resolver: '#{@userKeyResolver}'} 消费：
 * 同一 Key 在 Redis 中按令牌桶计数，超限请求返回 429（RATE_LIMIT）。</p>
 */
@Configuration
public class UserKeyResolverConfig {

    /** 用户维度限流 Key 前缀（已登录请求，X-Login-Id 透传） */
    private static final String KEY_PREFIX_USER = "u:";
    /** IP 维度限流 Key 前缀（游客请求，无 X-Login-Id） */
    private static final String KEY_PREFIX_IP = "ip:";
    /** 无法解析客户端 IP 时的兜底维度 */
    private static final String KEY_UNKNOWN_IP = "unknown";

    /**
     * 用户维度限流 Key 解析 Bean（Bean 名 userKeyResolver，路由 yml 经 SpEL {@code #{@userKeyResolver}} 引用）。
     *
     * <p>X-Login-Id 由网关鉴权过滤器（SaAuthWebFilter）写入：已登录请求走用户维度，避免单用户刷接口
     * 拖累同 IP 的其他用户；游客（白名单路径无 X-Login-Id）退回 IP 维度，防止全部游客共享同一计数桶。</p>
     *
     * @return KeyResolver 实例
     */
    @Bean
    public KeyResolver userKeyResolver() {
        return exchange -> {
            String loginId = exchange.getRequest().getHeaders().getFirst(HeaderConstants.X_LOGIN_ID);
            if (StringUtils.hasText(loginId)) {
                return Mono.just(KEY_PREFIX_USER + loginId);
            }
            return Mono.just(KEY_PREFIX_IP + resolveClientIp(exchange));
        };
    }

    /**
     * 解析客户端 IP（WebFlux 下 remoteAddress 可能为 null，兜底 unknown）。
     *
     * @param exchange 请求交换
     * @return 客户端 IP 字符串
     */
    private String resolveClientIp(ServerWebExchange exchange) {
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        if (remote == null || remote.getAddress() == null) {
            return KEY_UNKNOWN_IP;
        }
        return remote.getAddress().getHostAddress();
    }
}