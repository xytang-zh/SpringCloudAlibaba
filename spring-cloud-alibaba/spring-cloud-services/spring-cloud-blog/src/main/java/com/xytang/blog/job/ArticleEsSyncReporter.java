package com.xytang.blog.job;

import com.xytang.blog.es.ArticleEsSyncService;
import com.xytang.blog.exception.EsSyncException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * ES 同步真实实现（TASK-01 提供）。
 *
 * <p>把 XXL-JOB 补偿任务 {@link EsSyncCompensateJob} 的重试请求转发到文章 ES 同步服务
 * {@link ArticleEsSyncService}。本 Bean 注册后，{@link DefaultEsSyncReporter} 因
 * {@code @ConditionalOnMissingBean} 自动失效，补偿任务即走真实同步链路。</p>
 *
 * <p>仅处理 article 业务类型；comment 类型的 blog_es_sync_task 由 comment 服务侧补偿任务处理。
 * 同步内部失败会落 blog_es_sync_task 新记录（TASK-01 写入侧兜底），故补偿任务视为本轮结束。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ArticleEsSyncReporter implements EsSyncReporter {

    private final ArticleEsSyncService articleEsSyncService;

    /**
     * 重新同步一条文章到 ES（补偿任务重试入口）。
     *
     * @param bizType 业务类型（仅支持 article）
     * @param bizId   文章 ID
     * @throws EsSyncException 业务类型不支持时抛出
     */
    @Override
    public void report(String bizType, Long bizId) throws EsSyncException {
        if (!"article".equals(bizType)) {
            throw new EsSyncException("article 服务不支持的业务类型: " + bizType);
        }
        articleEsSyncService.syncArticle(bizId);
        log.info("[es-sync] 补偿重试完成 bizType={}, bizId={}", bizType, bizId);
    }
}