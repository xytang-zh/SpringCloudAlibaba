package com.xytang.blog.exception;

import com.xytang.common.core.exception.BusinessException;
import com.xytang.common.core.response.BizCode;

/**
 * ES 同步异常（补偿任务重试判定用）。
 *
 * <p>EsSyncReporter 同步失败时抛出，由补偿任务捕获并触发重试计数。继承 {@link BusinessException}
 * 以符合"禁止抛 RuntimeException"红线，且携带可读的错误信息记录 last_error。</p>
 */
public class EsSyncException extends BusinessException {

    private static final long serialVersionUID = 1L;

    /**
     * 构造 ES 同步异常（错误码 SYS_ERROR，属不可恢复系统错误）。
     *
     * @param message 错误信息（写入 blog_es_sync_task.last_error）
     */
    public EsSyncException(String message) {
        super(BizCode.SYS_ERROR, message);
    }

    /**
     * 构造 ES 同步异常（含底层原因）。
     *
     * @param message 错误信息
     * @param cause   底层异常
     */
    public EsSyncException(String message, Throwable cause) {
        super(BizCode.SYS_ERROR, message, cause == null ? null : cause.toString());
    }
}