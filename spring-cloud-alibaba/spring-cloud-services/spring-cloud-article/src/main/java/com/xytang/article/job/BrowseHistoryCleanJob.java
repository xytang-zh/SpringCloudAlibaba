package com.xytang.article.job;

import com.mongodb.client.result.DeleteResult;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;
import com.xytang.article.browsehistory.ArticleBrowseHistory;
import com.xytang.common.xxljob.util.JobLogUtil;

import java.time.LocalDateTime;

/**
 * 浏览历史清理任务（XXL-JOB Handler：browseHistoryCleanJob，建议每日执行）。
 *
 * <p>删除超过保留期（90 天）的浏览历史文档，按 browseTime 过滤，避免 Mongo 集合无限增长。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BrowseHistoryCleanJob {

    /** 浏览历史保留天数（与 BrowseHistoryServiceImpl 对齐） */
    private static final int RETENTION_DAYS = 90;

    private final MongoTemplate mongoTemplate;

    /**
     * 清理过期的浏览历史记录。
     */
    @XxlJob("browseHistoryCleanJob")
    public void clean() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(RETENTION_DAYS);
        Query query = Query.query(Criteria.where("browseTime").lt(threshold));
        DeleteResult result = mongoTemplate.remove(query, ArticleBrowseHistory.class);
        JobLogUtil.info("[browse-history-clean] 清理 {} 条过期浏览历史", result.getDeletedCount());
    }
}