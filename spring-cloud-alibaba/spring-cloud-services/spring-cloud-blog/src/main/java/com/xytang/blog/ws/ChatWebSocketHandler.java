package com.xytang.blog.ws;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xytang.blog.vo.ChatMessageVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 私信 WebSocket 处理器（/ws/chat）。
 *
 * <p>握手时经 Sa-Token 校验 token（取 URL query，WebSocket 握手无法携带自定义头），
 * 校验通过后维护 userId → session 映射并写入 Redis 在线状态；新私信经
 * {@link #pushMessage} 实时推送给接收方，断线由前端游标增量拉取兜底。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatWebSocketHandler extends TextWebSocketHandler {

    /** 在线状态 Redis Key 前缀（对齐缓存规范 spring-cloud:{service}:{biz}:{id}；私信迁入 blog 后服务名同步更新） */
    public static final String ONLINE_KEY_PREFIX = "spring-cloud:blog:chat:online:";

    /** 在线状态 TTL 秒数：心跳续期，异常断开遗留的 key 到期自动清理 */
    private static final long ONLINE_TTL_SECONDS = 60L;

    /** userId → WebSocketSession 映射（同一用户多端连接时后连覆盖前连，学习项目可接受） */
    private final Map<Long, WebSocketSession> sessions = new ConcurrentHashMap<>();

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 连接建立：解析并校验 token，注册会话并写入在线状态。
     *
     * @param session WebSocket 会话
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        Long userId = resolveUserId(session);
        if (userId == null) {
            closePolicyViolation(session);
            return;
        }
        sessions.put(userId, session);
        stringRedisTemplate.opsForValue()
                .set(onlineKey(userId), String.valueOf(userId), Duration.ofSeconds(ONLINE_TTL_SECONDS));
        log.info("私信 WebSocket 连接建立，userId={}", userId);
    }

    /**
     * 收到客户端消息：心跳 ping → pong，并续期在线 TTL（保活）。
     *
     * @param session WebSocket 会话
     * @param message 客户端消息
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        if ("ping".equals(message.getPayload())) {
            session.sendMessage(new TextMessage("pong"));
            Long userId = resolveUserId(session);
            if (userId != null) {
                stringRedisTemplate.opsForValue()
                        .set(onlineKey(userId), String.valueOf(userId), Duration.ofSeconds(ONLINE_TTL_SECONDS));
            }
        }
    }

    /**
     * 连接关闭：移除会话映射，Redis 在线状态仅在无其他连接时删除。
     *
     * @param session WebSocket 会话
     * @param status  关闭状态
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Long userId = resolveUserId(session);
        if (userId != null) {
            sessions.remove(userId, session);
            if (!sessions.containsKey(userId)) {
                stringRedisTemplate.delete(onlineKey(userId));
            }
            log.info("私信 WebSocket 连接关闭，userId={}，剩余连接={}", userId, sessions.size());
        }
    }

    /**
     * 实时推送新私信给接收方（尽力而为：发送失败仅记日志，前端重连后增量拉取兜底）。
     *
     * @param message 私信消息 VO
     */
    public void pushMessage(ChatMessageVO message) {
        WebSocketSession session = sessions.get(message.getReceiverId());
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            synchronized (session) {
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(message)));
            }
        } catch (IOException e) {
            log.warn("推送私信失败: {}", e.getMessage());
        }
    }

    /**
     * 查询用户是否在线（Redis 存在在线 key 即在线）。
     *
     * @param userId 用户 ID
     * @return true=在线
     */
    public boolean isOnline(Long userId) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(onlineKey(userId)));
    }

    /**
     * 拼装在线状态 Redis Key（供其他组件复用）。
     *
     * @param userId 用户 ID
     * @return Key
     */
    public static String onlineKey(Long userId) {
        return ONLINE_KEY_PREFIX + userId;
    }

    /**
     * 从 URL query 解析 token 并校验，返回登录用户 ID。
     *
     * @param session WebSocket 会话
     * @return 登录用户 ID；未携带 token 或校验失败返回 null
     */
    private Long resolveUserId(WebSocketSession session) {
        String query = session.getUri() == null ? null : session.getUri().getQuery();
        if (query == null) {
            return null;
        }
        String token = Arrays.stream(query.split("&"))
                .map(pair -> pair.split("=", 2))
                .filter(kv -> kv.length == 2 && "token".equals(kv[0]))
                .map(kv -> kv[1])
                .findFirst()
                .orElse(null);
        if (token == null) {
            return null;
        }
        try {
            Object loginId = StpUtil.getLoginIdByToken(token);
            return loginId == null ? null : Long.valueOf(loginId.toString());
        } catch (NotLoginException e) {
            return null;
        }
    }

    /**
     * token 校验失败时关闭连接（HTTP 403 语义）。
     *
     * @param session WebSocket 会话
     */
    private void closePolicyViolation(WebSocketSession session) {
        try {
            session.close(CloseStatus.POLICY_VIOLATION);
        } catch (IOException e) {
            log.warn("关闭鉴权失败 WebSocket 连接异常: {}", e.getMessage());
        }
    }
}