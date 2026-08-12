package com.xytang.gateway.controller;

import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.R;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * 网关本地降级端点：下游服务熔断/不可用时，由路由 CircuitBreaker 的 {@code fallbackUri: forward:/fallback/busy} 转发至此。
 *
 * <p>返回 R 包装的 503（BizCode.GW_DOWNSTREAM_UNAVAILABLE，code=50006），与全局异常处理器
 * （GatewayExceptionHandler）的降级语义一致：HTTP 状态码由 {@code @ResponseStatus} 固定 503，
 * 前端按 code=50006 走统一错误提示。forward 为网关内部转发，不经过鉴权 WebFilter 链。</p>
 */
@RestController
public class FallbackController {

    /**
     * 熔断降级响应：下游服务不可用（熔断打开/连不上）时返回 503。
     *
     * @return R 包装的降级响应（Mono 包裹，WebFlux 响应式）
     */
    @GetMapping("/fallback/busy")
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public Mono<R<Void>> busy() {
        return Mono.just(R.fail(BizCode.GW_DOWNSTREAM_UNAVAILABLE));
    }
}