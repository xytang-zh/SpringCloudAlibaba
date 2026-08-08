package com.xytang.article.service.impl;

import com.xytang.article.browsehistory.ArticleBrowseHistory;
import com.xytang.article.entity.Article;
import com.xytang.article.mapper.ArticleMapper;
import com.xytang.article.service.BrowseHistoryService;
import com.xytang.common.core.response.PageResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 浏览历史服务实现：写入用 MongoTemplate upsert（匹配唯一键则更新、否则插入），
 * 天然实现"同日去重、时间取最近"；查询按 browseTime 过滤最近 90 天并倒序。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BrowseHistoryServiceImpl implements BrowseHistoryService {

    /** 浏览历史保留天数 */
    private static final int RETENTION_DAYS = 90;

    private final MongoTemplate mongoTemplate;
    private final ArticleMapper articleMapper;

    /**
     * 记录浏览：查文章信息后 upsert 到 Mongo（同日去重）。
     *
     * @param userId    浏览用户 ID
     * @param articleId 文章 ID
     */
    @Override
    public void record(Long userId, Long articleId) {
        if (userId == null || articleId == null) {
            return;
        }
        Article article = articleMapper.selectById(articleId);
        if (article == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        // 唯一键匹配：命中则更新浏览时间（同日去重），未命中则插入（跨天/首次）
        Query query = Query.query(Criteria.where("userId").is(userId)
                .and("articleId").is(articleId)
                .and("browseDate").is(LocalDate.now().toString()));
        Update update = new Update()
                .set("articleTitle", article.getTitle())
                .set("authorId", article.getAuthorId())
                .set("browseTime", now)
                .setOnInsert("createTime", now);
        mongoTemplate.upsert(query, update, ArticleBrowseHistory.class);
    }

    /**
     * 分页查询浏览历史：仅最近 90 天，按浏览时间倒序。
     *
     * @param userId 用户 ID
     * @param page   页码
     * @param size   每页条数
     * @return 浏览历史分页结果
     */
    @Override
    public PageResult<ArticleBrowseHistory> page(Long userId, int page, int size) {
        LocalDateTime threshold = LocalDateTime.now().minusDays(RETENTION_DAYS);
        Query base = Query.query(Criteria.where("userId").is(userId)
                .and("browseTime").gte(threshold));
        long total = mongoTemplate.count(base, ArticleBrowseHistory.class);
        Query pageQuery = base
                .with(Sort.by(Sort.Order.desc("browseTime")))
                .skip((long) (page - 1) * size)
                .limit(size);
        List<ArticleBrowseHistory> records = mongoTemplate.find(pageQuery, ArticleBrowseHistory.class);
        return PageResult.of(records, total, page, size);
    }
}