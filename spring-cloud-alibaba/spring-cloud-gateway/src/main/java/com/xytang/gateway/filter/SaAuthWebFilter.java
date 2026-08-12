package com.xytang.gateway.filter;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.reactor.context.SaReactorSyncHolder;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xytang.common.core.constant.HeaderConstants;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.R;
import com.xytang.gateway.config.IgnorePathsProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * 网关全局鉴权 WebFilter（守护所有路由）。
 *
 * <p>工作链路（三步顺序不可调换）：
 * <ol>
 *   <li>Step 1 白名单判断（最优先）：{@code isIgnorePath(path)} 命中 → 走 Lenient 模式（Token 过期/无效也放行，不透传 X-Login-Id）；</li>
 *   <li>Step 2 Token 有效判断（仅 Lenient 内部）：白名单携带 Authorization 头 → 尝试校验，过期则视为游客；</li>
 *   <li>Step 3 登录态强校验（仅非白名单）：必须登录，通过则透传 {@code X-Login-Id} 头给下游；失败返回 401 + {@code R<Void>} JSON。</li>
 * </ol>
 *
 * <p>浏览器跨域预检请求（OPTIONS）不携带 Authorization 头、无业务语义，Step 1 前直接放行；
 * 链路后续的 CorsWebFilter 会为该请求追加 CORS 响应头，跳过鉴权避免非白名单路径误返回 401。</p>
 *
 * <p>说明：未采用 SaReactorFilter 的 setError（其返回值仅支持字符串、状态码固定 200），
 * 自定义 WebFilter 以实现 401 + R 结构的完整语义。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SaAuthWebFilter implements WebFilter, Ordered {

    /** 鉴权白名单配置（Nacos gateway.security.ignore-paths + application.yml 默认值） */
    private final IgnorePathsProperties ignorePathsProperties;

    /** JSON 序列化器（Spring Boot 自动配置） */
    private final ObjectMapper objectMapper;

    /** 过滤器顺序：在路由转发之前执行 */
    private static final int FILTER_ORDER = Ordered.HIGHEST_PRECEDENCE;

    /**
     * 鉴权过滤主流程（三步顺序严格为：OPTIONS → 白名单Lenient → 非白名单强校验）。
     *
     * @param exchange 当前请求交换
     * @param chain    过滤器链
     * @return 过滤结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        // Step 0: 浏览器跨域预检请求（OPTIONS）直接放行（链路后 CorsWebFilter 追加 CORS 头）
        if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod())) {
            return chain.filter(exchange);
        }
        String path = exchange.getRequest().getPath().value();
        // Step 1: 白名单判断（最优先，命中即 Lenient 模式，Token 过期也不拦截）
        if (isIgnorePath(path)) {
            return authenticateLenientWhiteList(exchange, chain);
        }
        // Step 3: 非白名单 → 登录态强校验（Token 过期必须 401）
        return validateAndPassThrough(exchange, chain);
    }

    /**
     * Step 2: 白名单场景 Lenient 鉴权（Token 有效时透传 X-Login-Id，过期/无效视为游客放行）。
     *
     * <p>顺序：先判断是否带 Authorization 头 → 无则直接游客放行；有则尝试校验，
     * NotLoginException（过期/无效）捕获后游客放行（不透传 X-Login-Id，避免下游误以过期 token 当登录态），
     * 其他系统异常降级游客放行（白名单页面不因 Redis 故障 500）。</p>
     *
     * @param exchange 请求交换
     * @param chain    过滤器链
     * @return 过滤结果
     */
    private Mono<Void> authenticateLenientWhiteList(ServerWebExchange exchange, WebFilterChain chain) {
        if (!exchange.getRequest().getHeaders().containsKey(HttpHeaders.AUTHORIZATION)) {
            return chain.filter(exchange);
        }
        // 白名单 + 有 Token：尝试校验并透传；过期/异常均降级游客放行（不拦截）
        return Mono.fromCallable(() -> SaReactorSyncHolder.setContext(exchange, () -> {
            StpUtil.checkLogin();
            return StpUtil.getLoginIdAsString();
        })).subscribeOn(Schedulers.boundedElastic())
          .flatMap(loginId -> {
              ServerHttpRequest mutated = exchange.getRequest().mutate()
                      .header(HeaderConstants.X_LOGIN_ID, loginId)
                      .headers(headers -> headers.remove(HttpHeaders.AUTHORIZATION))
                      .build();
              return chain.filter(exchange.mutate().request(mutated).build());
          }).onErrorResume(NotLoginException.class, e -> {
              // Token 过期/无效：白名单场景直接放行（视为游客），移除 Authorization 避免下游误判
              log.debug("白名单路径携带过期/无效 Token，降级游客放行，path={} cause={}",
                      exchange.getRequest().getPath().value(), e.getMessage());
              ServerHttpRequest mutated = exchange.getRequest().mutate()
                      .headers(headers -> headers.remove(HttpHeaders.AUTHORIZATION))
                      .build();
              return chain.filter(exchange.mutate().request(mutated).build());
          }).onErrorResume(e -> {
              // 其他系统异常（Redis 连接失败等）：白名单页面降级游客放行，不阻断主流程
              log.warn("白名单鉴权异常，降级游客放行，path={} cause={}",
                      exchange.getRequest().getPath().value(), e.getMessage());
              ServerHttpRequest mutated = exchange.getRequest().mutate()
                      .headers(headers -> headers.remove(HttpHeaders.AUTHORIZATION))
                      .build();
              return chain.filter(exchange.mutate().request(mutated).build());
          });
    }

    /**
     * 非白名单强校验：校验 Token 并透传 X-Login-Id 给下游（同时移除 Authorization 头，禁止 Token 泄露）。
     *
     * @param exchange 请求交换
     * @param chain    过滤器链
     * @return 过滤结果
     */
    private Mono<Void> validateAndPassThrough(ServerWebExchange exchange, WebFilterChain chain) {
        // 同步校验 Token（SaReactorSyncHolder.setContext 设置 Sa-Token 上下文并执行，
        // Mono.fromCallable + boundedElastic 把阻塞调用调度到非事件循环线程）
        return Mono.fromCallable(() -> SaReactorSyncHolder.setContext(exchange, () -> {
            StpUtil.checkLogin();
            return StpUtil.getLoginIdAsString();
        })).subscribeOn(Schedulers.boundedElastic())
          .flatMap(loginId -> {
              // 透传 X-Login-Id，并移除原始 Authorization 头（禁止 Token 泄露到下游）
              ServerHttpRequest mutated = exchange.getRequest().mutate()
                      .header(HeaderConstants.X_LOGIN_ID, loginId)
                      .headers(headers -> headers.remove(HttpHeaders.AUTHORIZATION))
                      .build();
              return chain.filter(exchange.mutate().request(mutated).build());
          }).onErrorResume(NotLoginException.class, e -> writeJson(exchange, HttpStatus.UNAUTHORIZED,
              R.fail(BizCode.GW_TOKEN_MISSING)))
            .onErrorResume(e -> {
                log.error("网关鉴权异常: {}", e.getMessage(), e);
                return writeJson(exchange, HttpStatus.INTERNAL_SERVER_ERROR, R.fail(BizCode.SYS_ERROR));
            });
    }

    /**
     * 判断路径是否命中白名单（AntPathMatcher 通配匹配）。
     *
     * @param path 请求路径
     * @return true=匿名放行
     */
    private boolean isIgnorePath(String path) {
        org.springframework.util.AntPathMatcher matcher = new org.springframework.util.AntPathMatcher();
        for (String pattern : ignorePathsProperties.getIgnorePaths()) {
            if (matcher.match(pattern, path)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 写入统一响应 JSON。
     *
     * @param exchange   请求交换
     * @param status     HTTP 状态码
     * @param r           统一响应对象
     * @return 响应写入的 Mono
     */
    private Mono<Void> writeJson(ServerWebExchange exchange, HttpStatus status, R<Void> r) {
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        try {
            DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(objectMapper.writeValueAsBytes(r));
            return exchange.getResponse().writeWith(Mono.just(buffer));
        } catch (JsonProcessingException e) {
            log.error("序列化鉴权响应失败: {}", e.getMessage());
            return Mono.empty();
        }
    }

    /**
     * 排序：最高优先级（先于业务路由执行）。
     *
     * @return 顺序值
     */
    @Override
    public int getOrder() {
        return FILTER_ORDER;
    }
}
