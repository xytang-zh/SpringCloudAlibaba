package com.xytang.system.monitor.ws;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;

import java.io.IOException;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 监控实时推送 WebSocket 处理器（/ws/monitor）。
 *
 * <p>持有一个并发安全的会话集合，MonitorSampler 每次采样完成后经
 * {@link #broadcast(String)} 把最新快照 JSON 推送给所有已连接前端。</p>
 */
@Slf4j
@Component
public class MonitorWebSocketHandler extends TextWebSocketHandler {

    /** 已连接的会话集合（并发安全，关闭时移除避免泄漏） */
    private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();

    /**
     * 连接建立：加入会话集合。
     *
     * @param session WebSocket 会话
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
        log.info("监控 WebSocket 连接建立，当前连接数: {}", sessions.size());
    }

    /**
     * 收到客户端消息：响应心跳 ping → pong，供前端判断连接存活。
     *
     * @param session WebSocket 会话
     * @param message 客户端消息
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        if ("ping".equals(message.getPayload())) {
            session.sendMessage(new TextMessage("pong"));
        }
    }

    /**
     * 连接关闭：从集合移除。
     *
     * @param session WebSocket 会话
     * @param status  关闭状态
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
        log.info("监控 WebSocket 连接关闭，当前连接数: {}", sessions.size());
    }

    /**
     * 广播快照 JSON 给所有已连接前端。
     *
     * @param message 快照 JSON 文本
     */
    public void broadcast(String message) {
        for (WebSocketSession session : sessions) {
            if (!session.isOpen()) {
                continue;
            }
            try {
                // 同步发送避免并发写同一会话导致异常
                synchronized (session) {
                    session.sendMessage(new TextMessage(message));
                }
            } catch (IOException e) {
                log.warn("推送监控快照失败: {}", e.getMessage());
            }
        }
    }

    /**
     * 当前连接数（供日志与测试验证会话无泄漏）。
     *
     * @return 会话数量
     */
    public int sessionCount() {
        return sessions.size();
    }
}