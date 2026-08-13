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
 *
 * <p>透传特例：{@code /api/auth/**} 是唯一「保留原始 Authorization 头」的下游路径
 * （见 {@link #isAuthServicePath(String)}）。auth 是 Token 的签发/治理服务
 * （logout/kickout 需真实 Token 定位并删除 Redis 会话存储），移除该头会导致其登录态接口
 * checkLogin 401；除 auth 外的所有下游服务维持「不透传原始 Token」红线。</p>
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

    /** auth 认证服务路径前缀（Token 签发/治理服务，Authorization 透传的唯一特例） */
    private static final String AUTH_SERVICE_PREFIX = "/api/auth";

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
     * <p>错误捕获范围仅限「鉴权阶段」：onErrorResume 只挂在 Token 校验 Mono 上，失败即降级为游客
     * （移除 Authorization 头）放行；「路由转发链」的下游错误（如 503 找不到实例）不再被本方法拦截，
     * 而是向上传播由 GatewayExceptionHandler 统一映射业务码 —— 若 catch 挂在整个链上，
     * 下游故障会被误判为鉴权异常，且降级分支会重复调用 chain.filter 造成请求二次转发。</p>
     *
     * @param exchange 请求交换
     * @param chain    过滤器链
     * @return 过滤结果
     */
    private Mono<Void> authenticateLenientWhiteList(ServerWebExchange exchange, WebFilterChain chain) {
        if (!exchange.getRequest().getHeaders().containsKey(HttpHeaders.AUTHORIZATION)) {
            return chain.filter(exchange);
        }
        // 鉴权阶段独立成 Mono：仅 Token 校验（Sa-Token + Redis），不含路由转发链
        Mono<ServerWebExchange> authMono = Mono.fromCallable(() -> SaReactorSyncHolder.setContext(exchange, () -> {
            StpUtil.checkLogin();
            return StpUtil.getLoginIdAsString();
        })).subscribeOn(Schedulers.boundedElastic()).map(loginId -> buildAuthedExchange(exchange, loginId));
        // 鉴权失败降级游客（移除 Authorization 后仅放行一次），路由失败则向上传播给 GatewayExceptionHandler
        return authMono
              .onErrorResume(NotLoginException.class, e -> {
                  // Token 过期/无效：白名单场景直接放行（视为游客），移除 Authorization 避免下游误判
                  log.debug("白名单路径携带过期/无效 Token，降级游客放行，path={} cause={}",
                          exchange.getRequest().getPath().value(), e.getMessage());
                  return Mono.just(stripAuthorization(exchange));
              })
              .onErrorResume(e -> {
                  // 鉴权系统异常（Redis 连接失败等）：白名单页面降级游客放行，不阻断主流程
                  log.warn("白名单鉴权异常，降级游客放行，path={} cause={}",
                          exchange.getRequest().getPath().value(), e.getMessage());
                  return Mono.just(stripAuthorization(exchange));
              })
              .flatMap(authedExchange -> chain.filter(authedExchange));
    }

    /**
     * 非白名单强校验：校验 Token 并透传 X-Login-Id 给下游（同时移除 Authorization 头，禁止 Token 泄露）。
     *
     * <p>错误捕获范围仅限「鉴权阶段」：NotLoginException → 401，其他鉴权系统异常 → 500；
     * 「路由转发链」的下游错误（如 503 Unable to find instance）不再被本方法兜底，
     * 而是向上传播由 GatewayExceptionHandler 精确映射业务码（503→GW_DOWNSTREAM_UNAVAILABLE），
     * 避免下游故障被误报为「网关鉴权异常」且塞进 500。</p>
     *
     * @param exchange 请求交换
     * @param chain    过滤器链
     * @return 过滤结果
     */
    private Mono<Void> validateAndPassThrough(ServerWebExchange exchange, WebFilterChain chain) {
        // 鉴权阶段独立成 Mono：同步校验 Token（SaReactorSyncHolder.setContext 设置 Sa-Token 上下文并执行，
        // Mono.fromCallable + boundedElastic 把阻塞调用调度到非事件循环线程）
        Mono<ServerWebExchange> authMono = Mono.fromCallable(() -> SaReactorSyncHolder.setContext(exchange, () -> {
            StpUtil.checkLogin();
            return StpUtil.getLoginIdAsString();
        })).subscribeOn(Schedulers.boundedElastic()).map(loginId -> buildAuthedExchange(exchange, loginId));
        // 鉴权失败在此终结（401/500 直接写响应），路由失败向上传播给 GatewayExceptionHandler（503→GW_DOWNSTREAM_UNAVAILABLE）
        return authMono
              .onErrorResume(NotLoginException.class, e -> writeJson(exchange, HttpStatus.UNAUTHORIZED,
                      R.fail(BizCode.GW_TOKEN_MISSING)).then(Mono.empty()))
              .onErrorResume(e -> {
                  log.error("网关鉴权异常: {}", e.getMessage(), e);
                  return writeJson(exchange, HttpStatus.INTERNAL_SERVER_ERROR,
                          R.fail(BizCode.SYS_ERROR)).then(Mono.empty());
              })
              .flatMap(authedExchange -> chain.filter(authedExchange));
    }

    /**
     * 构建透传 X-Login-Id 的请求交换（登录态由网关注入，除 auth 服务外移除 Authorization 防泄露）。
     *
     * <p>auth 路径（{@code /api/auth/**}）特例保留 Authorization：auth 是 Token 签发/治理服务，
     * logout/kickout 需真实 Token 删除 Redis 会话存储；其余路径移除 Authorization，Token 不泄露下游。</p>
     *
     * @param exchange 原始请求交换
     * @param loginId  当前登录用户 ID
     * @return 改造后的请求交换
     */
    private ServerWebExchange buildAuthedExchange(ServerWebExchange exchange, String loginId) {
        ServerHttpRequest.Builder builder = exchange.getRequest().mutate()
                .header(HeaderConstants.X_LOGIN_ID, loginId);
        if (!isAuthServicePath(exchange.getRequest().getPath().value())) {
            builder.headers(headers -> headers.remove(HttpHeaders.AUTHORIZATION));
        }
        return exchange.mutate().request(builder.build()).build();
    }

    /**
     * 游客放行场景的请求交换（移除 Authorization，避免下游把失效 Token 当登录态）。
     *
     * <p>auth 路径（{@code /api/auth/**}）特例保留 Authorization：auth 自身需区分
     * Token 过期（21007）与未登录（21009）两种语义，移除后只能盲答 21009。</p>
     *
     * @param exchange 原始请求交换
     * @return 移除 Authorization 后的请求交换（auth 路径原样返回）
     */
    private ServerWebExchange stripAuthorization(ServerWebExchange exchange) {
        if (isAuthServicePath(exchange.getRequest().getPath().value())) {
            return exchange;
        }
        ServerHttpRequest mutated = exchange.getRequest().mutate()
                .headers(headers -> headers.remove(HttpHeaders.AUTHORIZATION))
                .build();
        return exchange.mutate().request(mutated).build();
    }

    /**
     * 判断请求路径是否为 auth 认证服务（Authorization 透传的唯一特例）。
     *
     * <p>背景：auth 的 login/logout/me 需要读取真实 Token（token-name=Authorization），
     * 网关统一移除该头会导致其登录态接口 401（见 openspec/changes/fix-auth-me-gateway-token-name）。
     * 判定用路径前缀而非路由 id：本过滤器在路由匹配前执行，拿不到 route id。</p>
     *
     * @param path 请求路径
     * @return true=auth 服务路径
     */
    private boolean isAuthServicePath(String path) {
        return path.startsWith(AUTH_SERVICE_PREFIX);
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
