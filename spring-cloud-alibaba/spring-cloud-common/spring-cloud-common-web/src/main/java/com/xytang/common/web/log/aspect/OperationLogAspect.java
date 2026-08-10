package com.xytang.common.web.log.aspect;

import com.xytang.common.core.constant.HeaderConstants;
import com.xytang.common.mongo.document.OperationLogDoc;
import com.xytang.common.mongo.writer.MongoLogWriter;
import com.xytang.common.web.log.annotation.OperationLog;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 操作日志切面（自 spring-cloud-common-log 迁入，简化后并入 common-web）。
 *
 * <p>拦截 {@link OperationLog} 注解的方法，捕获请求 URL / 方法 / 关键入参（敏感字段脱敏）、
 * 响应结果摘要、耗时、操作人 ID（X-Login-Id）、客户端 IP。
 *
 * <p>落库策略：依赖 common-mongo 且配置 MongoDB 时，异步写入 {@code spring-cloud-common.common_operation_log}（不阻塞业务）；
 * 否则仅本地日志输出（快速诊断兜底）。
 */
@Aspect
@Component
@Slf4j
public class OperationLogAspect {

    private static final int RESPONSE_MAX_LEN = 2000;
    private static final int ARG_MAX_LEN = 500;

    /** 敏感参数关键字（脱敏替换为掩码，禁止明文落库） */
    private static final String[] SENSITIVE_KEYS = {"password", "pwd", "secret", "credential", "token",
        "authorization"};

    /** 脱敏掩码 */
    private static final String MASK = "******";

    private final ObjectProvider<MongoLogWriter> mongoLogWriterProvider;

    private final ObjectProvider<ThreadPoolTaskExecutor> executorProvider;

    public OperationLogAspect(ObjectProvider<MongoLogWriter> mongoLogWriterProvider,
                              ObjectProvider<ThreadPoolTaskExecutor> executorProvider) {
        this.mongoLogWriterProvider = mongoLogWriterProvider;
        this.executorProvider = executorProvider;
    }

    @Around("@annotation(operationLog)")
    public Object around(ProceedingJoinPoint pjp, OperationLog operationLog) throws Throwable {
        long start = System.currentTimeMillis();
        Map<String, Object> logEntry = new HashMap<>();
        logEntry.put("module", operationLog.module());
        logEntry.put("operation", operationLog.operation());
        logEntry.put("method", buildMethodSignature(pjp));
        logEntry.put("createTime", LocalDateTime.now().toString());

        HttpServletRequest req = currentRequest();
        Long userId = null;
        String ip = null;
        if (req != null) {
            logEntry.put("requestUrl", req.getRequestURI());
            logEntry.put("requestMethod", req.getMethod());
            ip = resolveIp(req);
            userId = parseLoginId(req.getHeader(HeaderConstants.X_LOGIN_ID));
            logEntry.put("ip", ip);
            logEntry.put("userId", userId);
        }

        String params = null;
        if (operationLog.saveRequest()) {
            params = sanitizeArgs(pjp.getArgs());
            logEntry.put("requestParams", params);
        }

        String resultMsg = null;
        try {
            Object result = pjp.proceed();
            logEntry.put("status", 1);
            if (operationLog.saveResponse() && result != null) {
                String resp = truncate(String.valueOf(result), RESPONSE_MAX_LEN);
                logEntry.put("response", resp);
                resultMsg = resp;
            }
            return result;
        } catch (RuntimeException e) {
            logEntry.put("status", 0);
            resultMsg = truncate(e.getMessage(), RESPONSE_MAX_LEN);
            logEntry.put("errorMsg", resultMsg);
            throw e;
        } finally {
            long costMs = System.currentTimeMillis() - start;
            if (operationLog.saveCost()) {
                logEntry.put("costMs", costMs);
            }
            log.info("[OperationLog] {}", logEntry);
            asyncPersist(operationLog, req, userId, ip, params, resultMsg, costMs);
        }
    }

    /**
     * 异步落库 operation_log：MongoLogWriter 与线程池都就绪时才写，否则仅本地日志。
     *
     * @param operationLog 操作日志注解
     * @param req          当前请求（可为 null）
     * @param userId       操作人 ID
     * @param ip           来源 IP
     * @param params       脱敏后的参数摘要
     * @param resultMsg    结果摘要
     * @param costMs       耗时（毫秒）
     */
    private void asyncPersist(OperationLog operationLog, HttpServletRequest req, Long userId, String ip,
                              String params, String resultMsg, long costMs) {
        MongoLogWriter writer = mongoLogWriterProvider.getIfAvailable();
        ThreadPoolTaskExecutor executor = executorProvider.getIfAvailable();
        if (writer == null || executor == null) {
            return;
        }
        OperationLogDoc doc = new OperationLogDoc();
        doc.setTraceId(MDC.get("traceId"));
        doc.setUserId(userId);
        doc.setModule(operationLog.module());
        doc.setAction(operationLog.operation());
        if (req != null) {
            doc.setRequestMethod(req.getMethod());
            doc.setRequestUri(req.getRequestURI());
        }
        doc.setParams(params);
        doc.setResultMsg(resultMsg);
        doc.setCostMs(costMs);
        doc.setIp(ip);
        doc.setCreateTime(LocalDateTime.now());
        executor.execute(() -> persistSafely(writer, doc));
    }

    /**
     * 写入失败仅告警，不影响业务（异步路径不允许抛异常到调用线程）。
     *
     * @param writer MongoDB 写入封装
     * @param doc    操作日志文档
     */
    private void persistSafely(MongoLogWriter writer, OperationLogDoc doc) {
        try {
            writer.saveOperationLog(doc);
        } catch (RuntimeException e) {
            log.warn("操作日志写入 MongoDB 失败: {}", e.getMessage());
        }
    }

    // 构建方法签名：类名.方法名，用于日志定位
    private String buildMethodSignature(ProceedingJoinPoint pjp) {
        MethodSignature sig = (MethodSignature) pjp.getSignature();
        return sig.getDeclaringType().getSimpleName() + "." + sig.getName();
    }

    // 获取当前请求（非 Web 线程时为 null，如定时任务）
    private HttpServletRequest currentRequest() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs == null ? null : attrs.getRequest();
    }

    // 解析客户端真实 IP：优先信任代理头 X-Forwarded-For，其次 X-Real-IP，最后 RemoteAddr
    private String resolveIp(HttpServletRequest req) {
        String ip = req.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank()) {
            return ip.split(",")[0].trim();
        }
        ip = req.getHeader("X-Real-IP");
        return ip != null && !ip.isBlank() ? ip : req.getRemoteAddr();
    }

    // X-Login-Id 为字符串，解析为 Long（非法返回 null）
    private Long parseLoginId(String loginId) {
        if (loginId == null || loginId.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(loginId);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // 拼接方法入参为 JSON 数组字符串，敏感字段脱敏 + 超长截断
    private String sanitizeArgs(Object[] args) {
        if (args == null || args.length == 0) {
            return "[]";
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < args.length; i++) {
            if (i > 0) {
                sb.append(",");
            }
            String s = args[i] == null ? "null" : sanitize(String.valueOf(args[i]));
            sb.append(truncate(s, ARG_MAX_LEN));
        }
        return sb.append("]").toString();
    }

    // 敏感关键字值脱敏：key=value / key:value 中的 value 替换为掩码
    private String sanitize(String raw) {
        String result = raw;
        for (String key : SENSITIVE_KEYS) {
            result = result.replaceAll("(?i)(" + key + "\\s*[=:]\\s*)([^,\\]\\s}'\"]+)", "$1" + MASK);
        }
        return result;
    }

    // 超长字符串截断并追加标记，避免响应/入参刷屏
    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() > max ? s.substring(0, max) + "...(truncated)" : s;
    }
}