package com.xytang.article.job;

import com.xytang.article.exception.EsSyncException;

/**
 * ES 同步重试入口（补偿任务调用）。
 *
 * <p>由 XXL-JOB 补偿任务 {@link EsSyncCompensateJob} 在重试失败项时调用，按业务类型与业务主键
 * 重新同步 ES。默认提供空实现（TASK-01 未落地时跳过）；TASK-01 落地后注入真实实现覆盖。</p>
 */
public interface EsSyncReporter {

    /**
     * 重新同步一条业务数据到 ES。
     *
     * @param bizType 业务类型：article / comment
     * @param bizId   业务主键（文章 ID / 评论 ID）
     * @throws EsSyncException 同步失败时抛出，由补偿任务捕获并记录重试
     */
    void report(String bizType, Long bizId) throws EsSyncException;
}