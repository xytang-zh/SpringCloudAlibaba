package com.xytang.system.job;

import com.xytang.common.mongo.document.OperationLogDoc;
import com.xytang.common.xxljob.util.JobLogUtil;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 操作日志按月归档任务（XXL-JOB Handler：operationLogArchiveHandler）。
 *
 * <p>将 MongoDB {@code operation_log} 集合中创建时间早于上月的数据按月归档到 MySQL 冷表
 * {@code system_operation_log_YYYYMM}（对齐 {@link OperationLogDoc} 字段 + {@code mongo_id} 唯一键幂等）。
 * 归档顺序为"先插入冷表、再删除源文档"（先插后删，防丢数据）；冷表按月动态建表。
 * cron 建议凌晨 2 点（0 0 2 * * ?）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OperationLogArchiveJob {

    /** 冷表名前缀（{@code system_operation_log_202607}） */
    private static final String COLD_TABLE_PREFIX = "system_operation_log_";

    /** 每月归档单据批大小（Mongo 分页拉取） */
    private static final int ARCHIVE_BATCH = 500;

    private final MongoTemplate mongoTemplate;
    private final JdbcTemplate jdbcTemplate;

    /**
     * 归档入口：分页拉取上月前的 operation_log 文档，插入冷表后删除源文档。
     */
    @XxlJob("operationLogArchiveHandler")
    public void archive() {
        LocalDateTime cutoff = getCutoffTime();
        JobLogUtil.info("[oplog-archive] 开始归档 createTime < {} 的操作日志", cutoff);
        long archived = 0;
        boolean hasMore = true;
        while (hasMore) {
            List<OperationLogDoc> batch = fetchBatch(cutoff, archived);
            if (batch.isEmpty()) {
                hasMore = false;
                continue;
            }
            archived = archived + archiveBatch(batch);
            hasMore = batch.size() >= ARCHIVE_BATCH;
        }
        JobLogUtil.info("[oplog-archive] 归档完成，共 {} 条", archived);
    }

    /**
     * 计算归档截止时间：上月最后一天（含）之前的数据归档。
     *
     * @return 归档截止时间（当月第一天，即归档 createTime 早于当月的数据）
     */
    private LocalDateTime getCutoffTime() {
        YearMonth currentMonth = YearMonth.now();
        return currentMonth.atDay(1).atStartOfDay();
    }

    /**
     * 分页拉取待归档文档（按 createTime 升序，跳过已归档偏移）。
     *
     * @param cutoff 归档截止时间
     * @param skip   跳过条数（分批游标）
     * @return 文档列表
     */
    private List<OperationLogDoc> fetchBatch(LocalDateTime cutoff, long skip) {
        Query query = Query.query(Criteria.where("createTime").lt(cutoff))
                .with(Sort.by(Sort.Order.asc("createTime")))
                .with(PageRequest.of(0, ARCHIVE_BATCH));
        query.skip((int) skip);
        return mongoTemplate.find(query, OperationLogDoc.class);
    }

    /**
     * 归档一批文档：按月份分组插入冷表，成功后删除源文档。
     *
     * @param batch 待归档文档
     * @return 归档成功条数
     */
    private long archiveBatch(List<OperationLogDoc> batch) {
        // 按月份分组，确保同月数据写入同张冷表
        java.util.Map<String, List<OperationLogDoc>> grouped = new java.util.HashMap<>();
        for (OperationLogDoc doc : batch) {
            String month = doc.getCreateTime().format(DateTimeFormatter.ofPattern("yyyyMM"));
            grouped.computeIfAbsent(month, k -> new ArrayList<>()).add(doc);
        }
        long count = 0;
        for (java.util.Map.Entry<String, List<OperationLogDoc>> entry : grouped.entrySet()) {
            count = count + insertColdTable(entry.getKey(), entry.getValue());
        }
        // 全部插入成功后才删除源文档（先插后删，防丢数据）
        for (OperationLogDoc doc : batch) {
            mongoTemplate.remove(doc);
        }
        JobLogUtil.info("[oplog-archive] 批次归档 {} 条，源文档已清理", batch.size());
        return count;
    }

    /**
     * 向指定月份冷表批量插入（mongo_id 唯一键幂等，冲突跳过）。
     *
     * @param month 月份（yyyyMM）
     * @param docs 文档列表
     * @return 插入条数
     */
    private long insertColdTable(String month, List<OperationLogDoc> docs) {
        String table = COLD_TABLE_PREFIX + month;
        ensureTable(table);
        String sql = "INSERT IGNORE INTO " + table
                + " (mongo_id, trace_id, user_id, username, module, action, request_method,"
                + " request_uri, params, result_msg, cost_ms, ip, create_time)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        long inserted = 0;
        for (OperationLogDoc doc : docs) {
            int rows = jdbcTemplate.update(sql,
                    doc.getId() == null ? null : doc.getId().toHexString(),
                    doc.getTraceId(),
                    doc.getUserId(),
                    doc.getUsername(),
                    doc.getModule(),
                    doc.getAction(),
                    doc.getRequestMethod(),
                    doc.getRequestUri(),
                    doc.getParams(),
                    doc.getResultMsg(),
                    doc.getCostMs(),
                    doc.getIp(),
                    doc.getCreateTime());
            if (rows > 0) {
                inserted = inserted + 1;
            }
        }
        return inserted;
    }

    /**
     * 确保指定冷表存在（按月动态建表，结构与 V1.2.0 模板一致）。
     *
     * @param table 目标表名
     */
    private void ensureTable(String table) {
        String ddl = "CREATE TABLE IF NOT EXISTS " + table + " ("
                + "id BIGINT NOT NULL COMMENT '主键 ID',"
                + "mongo_id VARCHAR(64) NOT NULL COMMENT 'MongoDB 源文档 _id',"
                + "trace_id VARCHAR(64) NULL COMMENT '链路追踪 ID',"
                + "user_id BIGINT NULL COMMENT '操作人 ID',"
                + "username VARCHAR(64) NULL COMMENT '操作人用户名',"
                + "module VARCHAR(64) NULL COMMENT '所属模块',"
                + "action VARCHAR(64) NULL COMMENT '动作描述',"
                + "request_method VARCHAR(16) NULL COMMENT 'HTTP 方法',"
                + "request_uri VARCHAR(255) NULL COMMENT '请求 URI',"
                + "params TEXT NULL COMMENT '参数摘要',"
                + "result_msg VARCHAR(500) NULL COMMENT '结果消息',"
                + "cost_ms BIGINT NULL COMMENT '耗时毫秒',"
                + "ip VARCHAR(64) NULL COMMENT '来源 IP',"
                + "create_time DATETIME NOT NULL COMMENT '操作时间',"
                + "PRIMARY KEY (id),"
                + "UNIQUE KEY uk_mongo_id (mongo_id),"
                + "KEY idx_create_time (create_time)"
                + ") DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '操作日志冷表'";
        jdbcTemplate.execute(ddl);
    }
}