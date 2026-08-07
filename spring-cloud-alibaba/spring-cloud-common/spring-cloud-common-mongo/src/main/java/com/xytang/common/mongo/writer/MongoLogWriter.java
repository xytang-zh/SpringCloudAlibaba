package com.xytang.common.mongo.writer;

import com.xytang.common.mongo.document.ArticleDraftDoc;
import com.xytang.common.mongo.document.BehaviorTraceDoc;
import com.xytang.common.mongo.document.OperationLogDoc;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;

/**
 * MongoDB 三集合通用写入封装（sca_log 库）。
 *
 * <p>供操作日志切面、行为埋点、文章草稿箱复用。集合与索引由 {@code script/sql/mongodb/01-init-collections.js}
 * 初始化，文档映射由 {@code @Document} 注解驱动，业务方无需直接操作 MongoTemplate。
 */
public class MongoLogWriter {

    private final MongoTemplate mongoTemplate;

    /**
     * 构造器注入 MongoTemplate（符合项目构造器注入红线）。
     *
     * @param mongoTemplate Spring Data MongoDB 模板
     */
    public MongoLogWriter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * 写入操作日志（operation_log）。
     *
     * @param doc 操作日志文档
     */
    public void saveOperationLog(OperationLogDoc doc) {
        mongoTemplate.insert(doc);
    }

    /**
     * 写入行为埋点（behavior_trace）。
     *
     * @param doc 行为埋点文档
     */
    public void saveBehaviorTrace(BehaviorTraceDoc doc) {
        mongoTemplate.insert(doc);
    }

    /**
     * 写入/更新文章草稿（article_draft，按 id 覆盖）。
     *
     * @param doc 草稿文档
     */
    public void saveArticleDraft(ArticleDraftDoc doc) {
        mongoTemplate.save(doc);
    }

    /**
     * 按作者查询草稿列表（更新时间倒序，支撑"我的草稿"）。
     *
     * @param authorId 作者 ID
     * @return 草稿文档列表
     */
    public List<ArticleDraftDoc> findArticleDraftsByAuthor(Long authorId) {
        Query query = Query.query(Criteria.where("authorId").is(authorId));
        query.with(Sort.by(Sort.Order.desc("updateTime")));
        return mongoTemplate.find(query, ArticleDraftDoc.class);
    }

    /**
     * 按主键查询草稿（_id 为雪花 ID 的 String）。
     *
     * @param id 草稿文档主键
     * @return 草稿文档或 null
     */
    public ArticleDraftDoc findArticleDraftById(String id) {
        return mongoTemplate.findById(id, ArticleDraftDoc.class);
    }

    /**
     * 删除草稿文档。
     *
     * @param id 草稿文档主键
     */
    public void deleteArticleDraft(String id) {
        Query query = Query.query(Criteria.where("_id").is(id));
        mongoTemplate.remove(query, ArticleDraftDoc.class);
    }
}