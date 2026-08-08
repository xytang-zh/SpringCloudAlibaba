package com.xytang.system.chat.config;

import com.xytang.system.chat.ws.ChatWebSocketHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 私信 WebSocket 配置：注册 {@code /ws/chat} 端点。
 *
 * <p>前端经网关 {@code ws://localhost:8080/ws/chat?token=xxx} 连接，网关 lb:ws 转发到本服务该端点；
 * 与 {@code monitor-ws} 同模式，Path 前缀与下游端点一致，不配 StripPrefix。</p>
 */
@Configuration
@EnableWebSocket
public class ChatWebSocketConfig implements WebSocketConfigurer {

    /** 私信 WebSocket 处理器 */
    private final ChatWebSocketHandler chatWebSocketHandler;

    /**
     * 构造注入。
     *
     * @param chatWebSocketHandler 私信 WebSocket 处理器
     */
    public ChatWebSocketConfig(ChatWebSocketHandler chatWebSocketHandler) {
        this.chatWebSocketHandler = chatWebSocketHandler;
    }

    /**
     * 注册 /ws/chat 端点。
     *
     * <p>开发环境放开跨域便于本地联调；鉴权在握手时经 token 校验完成。</p>
     *
     * @param registry WebSocket 处理器注册器
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(chatWebSocketHandler, "/ws/chat")
                .setAllowedOriginPatterns("*");
    }
}