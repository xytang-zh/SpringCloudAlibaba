package com.xytang.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xytang.gateway.config.IgnorePathsProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.springframework.web.server.WebHandler;
import org.springframework.web.server.handler.FilteringWebHandler;

import java.util.List;

/**
 * SaAuthWebFilter 对 OPTIONS 预检请求放行行为测试。
 *
 * <p>场景：浏览器跨域预检（OPTIONS）不携带 Authorization 头，网关须直接放行、
 * 由链路后续 CorsWebFilter 追加 CORS 响应头；真实请求（GET）不带 Token 仍须返回 401。</p>
 */
class SaAuthWebFilterOptionsTest {

    /**
     * 构造被测过滤器链：SaAuthWebFilter（先执行）+ CorsWebFilter（后执行），
     * 与真实网关过滤器顺序一致（SaAuthWebFilter 为最高优先级）。
     *
     * <p>注意：必须设置 {@code baseUrl}，否则 mock 请求 URI 为相对路径（无 scheme/host/port），
     * 触发 {@code CorsUtils.isSameOrigin} 的 Assert 校验异常，导致 CORS 处理器误判 403。</p>
     *
     * @return WebTestClient 客户端
     */
    private WebTestClient buildClient() {
        IgnorePathsProperties ignorePaths = new IgnorePathsProperties();
        ignorePaths.setIgnorePaths(List.of(
                "/api/auth/**",
                "/api/article/articles/**",
                "/api/article/articles/search",
                "/api/comments/search",
                "/api/system/enums/**"
        ));
        SaAuthWebFilter saAuthWebFilter = new SaAuthWebFilter(ignorePaths, new ObjectMapper());

        CorsConfiguration corsConfig = new CorsConfiguration();
        corsConfig.setAllowedOriginPatterns(List.of("http://localhost:5173"));
        corsConfig.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        corsConfig.setAllowedHeaders(List.of("*"));
        corsConfig.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfig);
        CorsWebFilter corsWebFilter = new CorsWebFilter(source);

        // WebTestClient.bindToWebFilter 在 Spring 6.2 已移除，改用 bindToWebHandler 包装过滤器链；
        // 目标 WebHandler 仅兜底（预检/未登录请求均会在过滤器链上被拦截返回，不会到达这里）
        WebHandler targetHandler = exchange -> exchange.getResponse().setComplete();
        FilteringWebHandler handler = new FilteringWebHandler(targetHandler, List.of(saAuthWebFilter, corsWebFilter));
        return WebTestClient.bindToWebHandler(handler)
                .configureClient()
                .baseUrl("http://localhost:8080")
                .build();
    }

    @Test
    @DisplayName("OPTIONS 预检请求直接放行：返回 200 且含 CORS 响应头")
    void optionsPreflightIsPassedWithoutToken() {
        buildClient().options()
                .uri("/api/system/users")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173");
    }

    @Test
    @DisplayName("对照：GET 不带 Token 访问非白名单路径仍返回 401")
    void getWithoutTokenOnProtectedPathReturns401() {
        buildClient().get()
                .uri("/api/system/users")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .exchange()
                .expectStatus().isUnauthorized();
    }
}