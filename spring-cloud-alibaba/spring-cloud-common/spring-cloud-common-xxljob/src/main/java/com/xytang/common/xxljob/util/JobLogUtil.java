package com.xytang.common.xxljob.util;

import com.xxl.job.core.context.XxlJobHelper;
import lombok.extern.slf4j.Slf4j;

/**
 * XXL-JOB 任务日志工具。
 *
 * <p>统一封装任务级日志输出：既写入 XXL-JOB Admin 任务执行日志（{@code XxlJobHelper.log}），
 * 又输出到应用自身日志（{@code log.info}），避免业务 Job 内重复两处日志调用。
 */
@Slf4j
public final class JobLogUtil {

    private JobLogUtil() {
    }

    /**
     * 输出任务级 info 日志（Admin 执行日志 + 应用日志双写）。
     *
     * @param message 日志模板
     * @param args    模板参数
     */
    public static void info(String message, Object... args) {
        String formatted = String.format(message, args);
        XxlJobHelper.log(formatted);
        log.info(formatted);
    }

    /**
     * 输出任务级 warn 日志（Admin 执行日志 + 应用日志双写）。
     *
     * @param message 日志模板
     * @param args    模板参数
     */
    public static void warn(String message, Object... args) {
        String formatted = String.format(message, args);
        XxlJobHelper.log(formatted);
        log.warn(formatted);
    }

    /**
     * 输出任务级 error 日志并附带异常堆栈（Admin 执行日志 + 应用日志双写）。
     *
     * @param message 日志模板
     * @param e       异常对象
     * @param args    模板参数
     */
    public static void error(Throwable e, String message, Object... args) {
        String formatted = String.format(message, args);
        XxlJobHelper.log(formatted);
        log.error(formatted, e);
    }
}