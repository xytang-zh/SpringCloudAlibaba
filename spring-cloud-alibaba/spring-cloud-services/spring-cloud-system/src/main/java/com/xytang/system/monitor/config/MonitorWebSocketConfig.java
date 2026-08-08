package com.xytang.system.monitor.config;

import com.xytang.system.monitor.ws.MonitorWebSocketHandler;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 监控 WebSocket 配置：注册 {@code /ws/monitor} 端点并装配监控配置属性。
 *
 * <p>前端经网关 {@code ws://localhost:8080/ws/monitor} 连接，网关 lb:ws 转发到本服务该端点。</p>
 */
@Configuration
@EnableWebSocket
@EnableConfigurationProperties(MonitorProperties.class)
public class MonitorWebSocketConfig implements WebSocketConfigurer {

    /** 监控实时推送处理器 */
    private final MonitorWebSocketHandler monitorWebSocketHandler;

    /**
     * 构造注入。
     *
     * @param monitorWebSocketHandler 监控 WebSocket 处理器
     */
    public MonitorWebSocketConfig(MonitorWebSocketHandler monitorWebSocketHandler) {
        this.monitorWebSocketHandler = monitorWebSocketHandler;
    }

    /**
     * 注册 /ws/monitor 端点。
     *
     * <p>开发环境放开跨域便于本地联调；生产环境建议按域名收敛。</p>
     *
     * @param registry WebSocket 处理器注册器
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(monitorWebSocketHandler, "/ws/monitor")
                .setAllowedOriginPatterns("*");
    }
}