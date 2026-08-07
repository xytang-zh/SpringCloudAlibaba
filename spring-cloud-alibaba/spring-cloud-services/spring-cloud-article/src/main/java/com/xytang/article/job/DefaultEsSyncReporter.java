package com.xytang.article.job;

import com.xytang.common.xxljob.util.JobLogUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * ES 同步默认空实现。
 *
 * <p>TASK-01（ES 全文检索接入）尚未落地真实同步逻辑时的兜底：收到补偿请求仅记录日志并跳过，
 * 避免补偿任务因无同步实现而报错。TASK-01 提供真实实现（@Component 实现 {@link EsSyncReporter}）
 * 后，本 Bean 因 {@link ConditionalOnMissingBean} 自动失效。</p>
 */
@Slf4j
@Component
@ConditionalOnMissingBean(EsSyncReporter.class)
public class DefaultEsSyncReporter implements EsSyncReporter {

    /**
     * 默认空实现：仅记录提示日志，跳过真实同步（TASK-01 落地后由真实实现覆盖）。
     *
     * @param bizType 业务类型
     * @param bizId   业务主键
     */
    @Override
    public void report(String bizType, Long bizId) {
        JobLogUtil.warn("[es-sync] 默认空实现跳过同步 bizType={}, bizId={}（TASK-01 落地后生效）", bizType, bizId);
    }
}