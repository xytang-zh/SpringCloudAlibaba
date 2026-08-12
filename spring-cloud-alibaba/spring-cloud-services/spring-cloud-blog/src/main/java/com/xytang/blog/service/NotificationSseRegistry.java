package com.xytang.blog.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 站内消息未读数 SSE 连接注册表（blog 单实例内存实现）。
 *
 * <p>每个登录用户最多持有一个 {@link SseEmitter} 长连接（同一用户重复注册时新连接覆盖旧连接）；
 * 连接超时（1 小时）/完成/异常时自动移除对应条目，避免内存泄漏。
 * 心跳：每 30s 向全部在线连接发送 comment 事件（防网关/代理空闲断连）。</p>
 *
 * <p><b>多实例边界</b>：本注册表仅覆盖当前 blog 实例；多实例部署时未读数推送
 * 需改为 Redis pub/sub 广播（Non-Goal，此处仅注释说明）。</p>
 */
@Slf4j
@Component
public class NotificationSseRegistry {

    /** 连接超时时间（毫秒）：1 小时，超时后由容器回调 onTimeout 并移除 */
    private static final long EMITTER_TIMEOUT_MS = 3600_000L;

    /** 心跳间隔（毫秒）：30s，防网关/代理空闲断连 */
    private static final long HEARTBEAT_INTERVAL_MS = 30_000L;

    /** 未读数推送事件名（与前端 NavBar SSE 订阅事件名对齐） */
    private static final String UNREAD_COUNT_EVENT = "notification:unread-count";

    /** 注册表：userId → 该用户在线 SSE 连接 */
    private final ConcurrentHashMap<Long, SseEmitter> registry = new ConcurrentHashMap<>();

    /**
     * 注册用户的长连接：创建 1 小时超时的 emitter，并绑定完成/超时/异常的自动移除回调。
     *
     * @param userId 当前登录用户 ID（接收方）
     * @return 已注册的 emitter（由 Controller 直接返回给 Servlet 容器）
     */
    public SseEmitter register(Long userId) {
        // lambda 捕获用 final 局部变量（方法参数虽为 effectively final，显式 final 更稳妥）
        final Long uid = userId;
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        emitter.onCompletion(() -> registry.remove(uid, emitter));
        emitter.onTimeout(() -> {
            registry.remove(uid, emitter);
            log.debug("SSE 连接超时移除，userId={}", uid);
        });
        emitter.onError(error -> {
            registry.remove(uid, emitter);
            log.debug("SSE 连接异常移除，userId={}，cause={}", uid, error.getMessage());
        });
        // 同一用户新连接覆盖旧连接（旧连接由容器超时兜底关闭）
        registry.put(userId, emitter);
        log.info("SSE 连接注册，userId={}，当前在线连接数={}", userId, registry.size());
        return emitter;
    }

    /**
     * 判断用户是否存在活跃连接（推送前零开销预检，无连接时不查询计数）。
     *
     * @param userId 用户 ID
     * @return true=存在活跃连接
     */
    public boolean hasConnection(Long userId) {
        return registry.containsKey(userId);
    }

    /**
     * 向用户推送未读数事件（无连接时零开销直接返回）。
     *
     * @param userId 接收方用户 ID
     * @param count  最新未读数（调用方已按权威计数查询）
     */
    public void pushUnreadCount(Long userId, long count) {
        SseEmitter emitter = registry.get(userId);
        if (emitter == null) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().name(UNREAD_COUNT_EVENT).data(count));
        } catch (IOException | IllegalStateException e) {
            // 连接已断开/已提交：移除注册，避免后续推送反复失败
            registry.remove(userId, emitter);
            log.debug("SSE 推送未读数失败，移除连接，userId={}，cause={}", userId, e.getMessage());
        }
    }

    /**
     * 心跳任务：每 30s 向全部在线连接发送 comment 事件（防网关/代理空闲断连）。
     * 发送失败的连接视为已断开并移除。
     */
    @Scheduled(fixedRate = HEARTBEAT_INTERVAL_MS)
    public void heartbeat() {
        registry.forEach((userId, emitter) -> {
            try {
                emitter.send(SseEmitter.event().comment("heartbeat"));
            } catch (IOException | IllegalStateException e) {
                registry.remove(userId, emitter);
                log.debug("SSE 心跳发送失败，移除连接，userId={}，cause={}", userId, e.getMessage());
            }
        });
    }
}