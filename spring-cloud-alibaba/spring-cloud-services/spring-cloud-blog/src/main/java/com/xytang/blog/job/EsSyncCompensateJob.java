package com.xytang.blog.job;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.xytang.blog.entity.ArticleEsSyncTask;
import com.xytang.blog.exception.EsSyncException;
import com.xytang.blog.mapper.ArticleEsSyncTaskMapper;
import com.xytang.common.xxljob.util.JobLogUtil;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * ES 增量补偿任务（XXL-JOB Handler：esSyncCompensateHandler）。
 *
 * <p>消费 TASK-01 的本地消息表 {@code blog_es_sync_task}：扫描待处理（sync_status=0）或失败（sync_status=2）
 * 且重试次数未达上限（小于 5）的记录，逐条调用 {@link EsSyncReporter} 重新同步 ES。
 * 成功置 sync_status=1；失败重试计数 +1 并置 sync_status=2、记录 last_error；达到重试上限记录人工处理。</p>
 *
 * <p>表不存在容忍：TASK-01 未落地时 blog_es_sync_task 表尚不存在，任务先做表存在性检查，缺失则跳过并记录提示，
 * 不抛异常导致任务失败。cron 建议每 5 分钟执行一次（在 XXL-JOB Admin 中配置）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EsSyncCompensateJob {

    /** 待处理状态：0=pending */
    private static final int STATUS_PENDING = 0;

    /** 成功状态：1=success */
    private static final int STATUS_SUCCESS = 1;

    /** 失败状态：2=failed */
    private static final int STATUS_FAILED = 2;

    /** 重试次数上限（达到后保留失败状态并记录人工处理日志） */
    private static final int MAX_RETRY = 5;

    /** 单批扫描上限 */
    private static final int BATCH_LIMIT = 100;

    private final ArticleEsSyncTaskMapper esSyncTaskMapper;
    private final EsSyncReporter esSyncReporter;

    /**
     * 补偿任务入口：扫描待重试记录并逐条重试 ES 同步。
     */
    @XxlJob("esSyncCompensateHandler")
    public void compensate() {
        // 容忍 TASK-01 未落地：表不存在时跳过，不抛异常
        if (esSyncTaskMapper.countTableNamed("blog_es_sync_task") == 0) {
            JobLogUtil.warn("[es-sync] blog_es_sync_task 表不存在，跳过补偿（TASK-01 未落地）");
            return;
        }
        List<ArticleEsSyncTask> pending = esSyncTaskMapper.selectPendingRetry(BATCH_LIMIT);
        if (pending.isEmpty()) {
            JobLogUtil.info("[es-sync] 无待补偿记录，本次跳过");
            return;
        }
        JobLogUtil.info("[es-sync] 开始补偿 {} 条记录", pending.size());
        for (ArticleEsSyncTask task : pending) {
            retryOne(task);
        }
    }

    /**
     * 重试单条记录：调 ES 同步入口，按结果流转状态。
     *
     * @param task 待重试记录
     */
    private void retryOne(ArticleEsSyncTask task) {
        try {
            esSyncReporter.report(task.getBizType(), task.getBizId());
            markSuccess(task);
            JobLogUtil.info("[es-sync] 补偿成功 bizType={}, bizId={}", task.getBizType(), task.getBizId());
        } catch (EsSyncException e) {
            markFailedAndRetry(task, e);
        }
    }

    /**
     * 同步成功：置 sync_status=1。
     *
     * @param task 记录
     */
    private void markSuccess(ArticleEsSyncTask task) {
        esSyncTaskMapper.update(null, new UpdateWrapper<ArticleEsSyncTask>()
                .eq("id", task.getId())
                .set("sync_status", STATUS_SUCCESS)
                .set("last_error", null)
                .set("update_time", LocalDateTime.now()));
    }

    /**
     * 同步失败：重试次数 +1、置 sync_status=2、记录失败原因；达到上限保留失败状态并记人工处理。
     *
     * @param task 记录
     * @param e    异常
     */
    private void markFailedAndRetry(ArticleEsSyncTask task, EsSyncException e) {
        int nextRetry = (task.getRetryCount() == null ? 0 : task.getRetryCount()) + 1;
        String lastError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        esSyncTaskMapper.update(null, new UpdateWrapper<ArticleEsSyncTask>()
                .eq("id", task.getId())
                .set("sync_status", STATUS_FAILED)
                .set("retry_count", nextRetry)
                .set("last_error", lastError)
                .set("update_time", LocalDateTime.now()));
        if (nextRetry >= MAX_RETRY) {
            JobLogUtil.error(e, "[es-sync] 补偿达上限（{} 次），需人工处理 bizType={}, bizId={}",
                    MAX_RETRY, task.getBizType(), task.getBizId());
        } else {
            JobLogUtil.error(e, "[es-sync] 补偿失败 bizType={}, bizId={}, 第 {} 次",
                    task.getBizType(), task.getBizId(), nextRetry);
        }
    }
}