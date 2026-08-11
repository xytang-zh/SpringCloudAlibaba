package com.xytang.blog.es;

import cn.hutool.core.util.IdUtil;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xytang.blog.entity.Article;
import com.xytang.blog.entity.ArticleEsSyncTask;
import com.xytang.blog.enums.ArticleStatus;
import com.xytang.blog.enums.SyncStatus;
import com.xytang.blog.mapper.ArticleMapper;
import com.xytang.blog.mapper.ArticleEsSyncTaskMapper;
import com.xytang.blog.util.MarkdownTextUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.elasticsearch.UncategorizedElasticsearchException;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.query.IndexQuery;
import org.springframework.data.elasticsearch.core.query.IndexQueryBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 文章 ES 同步服务：全量灌入 + 增量同步。
 *
 * <p>全量：分页拉取已发布文章（status=3）批量写入 blog_article，按 id 覆盖幂等；
 * 由启动开关或手动端点触发。增量：写库事务提交后调用，已发布→入索引，删除/非发布→出索引。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArticleEsSyncService {

    /** 全量同步每批条数（控制单次 bulk 大小，避免大页拖垮内存与 ES） */
    private static final int PAGE_SIZE = 100;

    /** 失败原因最大长度（对齐 blog_es_sync_task.last_error 列宽 500） */
    private static final int MAX_ERROR_LENGTH = 500;

    private final ArticleMapper articleMapper;
    private final ElasticsearchOperations esOperations;
    private final ArticleEsSyncTaskMapper esSyncTaskMapper;

    /**
     * 全量同步：分页拉取全部已发布文章，批量写入 ES 索引。
     *
     * <p>幂等：按文章 id 覆盖写，重复执行不产生重复文档；适合首次部署灌入与手动重建。</p>
     */
    public void fullSync() {
        // 仅灌入已发布且未隐藏的文章；隐藏文章由 syncArticle 从索引移除，搜索侧自然不含
        long total = articleMapper.selectCount(publishedVisibleWrapper());
        long pages = (total + PAGE_SIZE - 1) / PAGE_SIZE;
        for (int page = 1; page <= pages; page++) {
            IPage<Article> result = articleMapper.selectPage(new Page<>(page, PAGE_SIZE), publishedVisibleWrapper());
            List<IndexQuery> queries = result.getRecords().stream()
                    .map(this::toIndexQuery)
                    .toList();
            if (!queries.isEmpty()) {
                esOperations.bulkIndex(queries, esOperations.indexOps(ArticleIndex.class).getIndexCoordinates());
            }
        }
        log.info("[es] 文章全量同步完成，共 {} 篇", total);
    }

    /**
     * 增量同步单篇文章：文章仍为已发布则入索引，否则从索引移除。
     *
     * <p>应在文章写库事务提交后调用（禁止在事务内调 ES，避免拖长事务）。
     * ES 写失败不抛给业务方，改为落 blog_es_sync_task 兜底表，由 TASK-02 补偿任务重试，
     * 接受写库与索引的最终一致。</p>
     *
     * @param articleId 文章 ID
     */
    public void syncArticle(Long articleId) {
        try {
            Article article = articleMapper.selectById(articleId);
            if (article == null || !Objects.equals(ArticleStatus.PUBLISHED, article.getStatus())
                    || isHidden(article)) {
                // 已删除/非发布/隐藏：从索引移除，保证搜索结果不再出现未公开内容
                esOperations.delete(articleId.toString(),
                        esOperations.indexOps(ArticleIndex.class).getIndexCoordinates());
                return;
            }
            esOperations.save(toArticleIndex(article),
                    esOperations.indexOps(ArticleIndex.class).getIndexCoordinates());
        } catch (UncategorizedElasticsearchException | ElasticsearchException e) {
            recordSyncTask(articleId, "UPDATE", e.getMessage());
        }
    }

    /**
     * 从索引移除单篇文章（删除/下架/驳回时调用，失败落兜底表）。
     *
     * @param articleId 文章 ID
     */
    public void removeArticle(Long articleId) {
        try {
            esOperations.delete(articleId.toString(),
                    esOperations.indexOps(ArticleIndex.class).getIndexCoordinates());
        } catch (UncategorizedElasticsearchException | ElasticsearchException e) {
            recordSyncTask(articleId, "DELETE", e.getMessage());
        }
    }

    /**
     * ES 同步失败落本地消息表 blog_es_sync_task（pending），供 TASK-02 补偿任务重试。
     *
     * @param bizId   业务主键（文章 ID）
     * @param action  动作（UPDATE/DELETE）
     * @param message 失败原因（截断至 500 字符）
     */
    private void recordSyncTask(Long bizId, String action, String message) {
        ArticleEsSyncTask task = new ArticleEsSyncTask();
        task.setId(IdUtil.getSnowflakeNextId());
        task.setBizType("article");
        task.setBizId(bizId);
        task.setAction(action);
        task.setSyncStatus(SyncStatus.PENDING);
        task.setRetryCount(0);
        task.setLastError(StringUtils.hasText(message) ? truncate(message, MAX_ERROR_LENGTH) : "unknown");
        task.setCreateTime(LocalDateTime.now());
        esSyncTaskMapper.insert(task);
        log.warn("[es] 文章同步 ES 失败，已落 blog_es_sync_task 兜底，articleId={}, action={}, error={}",
                bizId, action, task.getLastError());
    }

    // 截断失败原因到指定长度，避免超出 last_error 列宽
    private String truncate(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    // 组装 ES 批量写请求（IndexQuery，含 id 与文档对象）
    private IndexQuery toIndexQuery(Article article) {
        return new IndexQueryBuilder()
                .withId(String.valueOf(article.getId()))
                .withObject(toArticleIndex(article))
                .build();
    }

    // 已发布且未隐藏文章的查询条件（全量同步用，隐藏文章不进索引）
    private LambdaQueryWrapper<Article> publishedVisibleWrapper() {
        return new LambdaQueryWrapper<Article>()
                .eq(Article::getStatus, ArticleStatus.PUBLISHED)
                .eq(Article::getIsHidden, 0);
    }

    // 是否隐藏（null 视为否）
    private boolean isHidden(Article article) {
        return article.getIsHidden() != null && article.getIsHidden() == 1;
    }

    // Article 实体 → 索引文档（字段对齐 blog_article，正文取 Markdown 纯文本分词）
    private ArticleIndex toArticleIndex(Article article) {
        ArticleIndex index = new ArticleIndex();
        index.setId(article.getId());
        index.setTitle(article.getTitle());
        index.setContent(MarkdownTextUtil.plainText(article.getContentMd()));
        index.setAuthorId(article.getAuthorId());
        index.setStatus(article.getStatus().getCode());
        index.setViews(article.getViews());
        index.setLikes(article.getLikes());
        index.setFavorites(article.getFavorites());
        index.setComments(article.getComments());
        index.setPublishTime(article.getPublishTime());
        return index;
    }
}