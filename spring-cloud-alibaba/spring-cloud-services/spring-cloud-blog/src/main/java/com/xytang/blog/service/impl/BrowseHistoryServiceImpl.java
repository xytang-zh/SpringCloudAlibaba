package com.xytang.blog.service.impl;

import com.xytang.blog.entity.Article;
import com.xytang.blog.entity.ArticleBrowseHistory;
import com.xytang.blog.mapper.ArticleMapper;
import com.xytang.blog.service.BrowseHistoryService;
import com.xytang.blog.util.MarkdownTextUtil;
import com.xytang.blog.vo.BrowseHistoryVO;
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
import java.util.Map;
import java.util.stream.Collectors;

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
     * 分页查询浏览历史：仅最近 90 天，按浏览时间倒序，补充完整文章数据。
     *
     * @param userId 用户 ID
     * @param page   页码
     * @param size   每页条数
     * @return 浏览历史分页结果
     */
    @Override
    public PageResult<BrowseHistoryVO> page(Long userId, int page, int size) {
        LocalDateTime threshold = LocalDateTime.now().minusDays(RETENTION_DAYS);
        Query base = Query.query(Criteria.where("userId").is(userId)
                .and("browseTime").gte(threshold));
        long total = mongoTemplate.count(base, ArticleBrowseHistory.class);
        Query pageQuery = base
                .with(Sort.by(Sort.Order.desc("browseTime")))
                .skip((long) (page - 1) * size)
                .limit(size);
        List<ArticleBrowseHistory> records = mongoTemplate.find(pageQuery, ArticleBrowseHistory.class);
        return PageResult.of(toVOList(records), total, page, size);
    }

    /**
     * 浏览历史文档 → VO：按文章 ID 批量查询文章，补充摘要/发布时间/互动计数。
     * 文章已（逻辑）删除时回退浏览时快照的标题/作者，互动计数按 0 兜底。
     *
     * @param records 浏览历史文档列表
     * @return VO 列表
     */
    private List<BrowseHistoryVO> toVOList(List<ArticleBrowseHistory> records) {
        if (records.isEmpty()) {
            return List.of();
        }
        List<Long> articleIds = records.stream().map(ArticleBrowseHistory::getArticleId).toList();
        Map<Long, Article> articleMap = articleMapper.selectBatchIds(articleIds).stream()
                .collect(Collectors.toMap(Article::getId, article -> article));
        return records.stream().map(record -> {
            BrowseHistoryVO vo = new BrowseHistoryVO();
            vo.setArticleId(String.valueOf(record.getArticleId()));
            vo.setArticleTitle(record.getArticleTitle());
            vo.setAuthorId(String.valueOf(record.getAuthorId()));
            vo.setBrowseTime(record.getBrowseTime());
            Article article = articleMap.get(record.getArticleId());
            if (article == null) {
                vo.setViews(0L);
                vo.setLikes(0L);
                vo.setFavorites(0L);
                vo.setComments(0L);
                return vo;
            }
            vo.setExcerpt(MarkdownTextUtil.excerpt(article.getContentMd()));
            vo.setPublishTime(article.getPublishTime());
            vo.setViews(article.getViews());
            vo.setLikes(article.getLikes());
            vo.setFavorites(article.getFavorites());
            vo.setComments(article.getComments());
            return vo;
        }).collect(Collectors.toList());
    }
}