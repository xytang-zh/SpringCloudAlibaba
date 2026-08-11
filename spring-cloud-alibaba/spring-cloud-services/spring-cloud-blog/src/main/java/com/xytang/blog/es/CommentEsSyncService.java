package com.xytang.blog.es;

import cn.hutool.core.util.IdUtil;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xytang.blog.entity.Comment;
import com.xytang.blog.entity.CommentEsSyncTask;
import com.xytang.blog.enums.CommentStatus;
import com.xytang.blog.enums.SyncStatus;
import com.xytang.blog.mapper.CommentEsSyncTaskMapper;
import com.xytang.blog.mapper.CommentMapper;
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
 * 评论 ES 同步服务：全量灌入 + 增量同步。
 *
 * <p>全量：分页拉取对外可见评论（status=2）批量写入 blog_comment，按 id 覆盖幂等；
 * 由启动开关或手动端点触发。增量：评论创建即入索引，删除出索引。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CommentEsSyncService {

    /** 全量同步每批条数（控制单次 bulk 大小） */
    private static final int PAGE_SIZE = 100;

    /** 失败原因最大长度（对齐 blog_es_sync_task.last_error 列宽 500） */
    private static final int MAX_ERROR_LENGTH = 500;

    private final CommentMapper commentMapper;
    private final ElasticsearchOperations esOperations;
    private final CommentEsSyncTaskMapper esSyncTaskMapper;

    /**
     * 全量同步：分页拉取全部对外可见评论，批量写入 ES 索引。
     *
     * <p>幂等：按评论 id 覆盖写，重复执行不产生重复文档；适合首次部署灌入与手动重建。</p>
     */
    public void fullSync() {
        long total = commentMapper.selectCount(new LambdaQueryWrapper<Comment>()
                .eq(Comment::getStatus, CommentStatus.APPROVED));
        long pages = (total + PAGE_SIZE - 1) / PAGE_SIZE;
        for (int page = 1; page <= pages; page++) {
            IPage<Comment> result = commentMapper.selectPage(new Page<>(page, PAGE_SIZE),
                    new LambdaQueryWrapper<Comment>().eq(Comment::getStatus, CommentStatus.APPROVED));
            List<IndexQuery> queries = result.getRecords().stream()
                    .map(this::toIndexQuery)
                    .toList();
            if (!queries.isEmpty()) {
                esOperations.bulkIndex(queries, esOperations.indexOps(CommentIndex.class).getIndexCoordinates());
            }
        }
        log.info("[es] 评论全量同步完成，共 {} 条", total);
    }

    /**
     * 增量同步单条评论：评论仍为对外可见则入索引，否则从索引移除。
     *
     * <p>应在评论写库事务提交后调用（禁止在事务内调 ES，避免拖长事务）。
     * ES 写失败不抛给业务方，改为落 blog_es_sync_task 兜底表，由 TASK-02 补偿任务重试，
     * 接受写库与索引的最终一致。</p>
     *
     * @param commentId 评论 ID
     */
    public void syncComment(Long commentId) {
        try {
            Comment comment = commentMapper.selectById(commentId);
            if (comment == null || !Objects.equals(CommentStatus.APPROVED, comment.getStatus())) {
                // 已删除或非对外可见状态：从索引移除，保证搜索结果不再出现未公开评论
                esOperations.delete(commentId.toString(),
                        esOperations.indexOps(CommentIndex.class).getIndexCoordinates());
                return;
            }
            esOperations.save(toCommentIndex(comment),
                    esOperations.indexOps(CommentIndex.class).getIndexCoordinates());
        } catch (UncategorizedElasticsearchException | ElasticsearchException e) {
            recordSyncTask(commentId, "UPDATE", e.getMessage());
        }
    }

    /**
     * 从索引移除单条评论（驳回/删除时调用，失败落兜底表）。
     *
     * @param commentId 评论 ID
     */
    public void removeComment(Long commentId) {
        try {
            esOperations.delete(commentId.toString(),
                    esOperations.indexOps(CommentIndex.class).getIndexCoordinates());
        } catch (UncategorizedElasticsearchException | ElasticsearchException e) {
            recordSyncTask(commentId, "DELETE", e.getMessage());
        }
    }

    /**
     * ES 同步失败落本地消息表 blog_es_sync_task（pending），供 TASK-02 补偿任务重试。
     *
     * @param bizId   业务主键（评论 ID）
     * @param action  动作（UPDATE/DELETE）
     * @param message 失败原因（截断至 500 字符）
     */
    private void recordSyncTask(Long bizId, String action, String message) {
        CommentEsSyncTask task = new CommentEsSyncTask();
        task.setId(IdUtil.getSnowflakeNextId());
        task.setBizType("comment");
        task.setBizId(bizId);
        task.setAction(action);
        task.setSyncStatus(SyncStatus.PENDING);
        task.setRetryCount(0);
        task.setLastError(StringUtils.hasText(message) ? truncate(message, MAX_ERROR_LENGTH) : "unknown");
        task.setCreateTime(LocalDateTime.now());
        esSyncTaskMapper.insert(task);
        log.warn("[es] 评论同步 ES 失败，已落 blog_es_sync_task 兜底，commentId={}, action={}, error={}",
                bizId, action, task.getLastError());
    }

    // 截断失败原因到指定长度，避免超出 last_error 列宽
    private String truncate(String text, int maxLength) {
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    // 组装 ES 批量写请求（IndexQuery，含 id 与文档对象）
    private IndexQuery toIndexQuery(Comment comment) {
        return new IndexQueryBuilder()
                .withId(String.valueOf(comment.getId()))
                .withObject(toCommentIndex(comment))
                .build();
    }

    // Comment 实体 → 索引文档（字段对齐 t_comment，评论内容为纯文本分词）
    private CommentIndex toCommentIndex(Comment comment) {
        CommentIndex index = new CommentIndex();
        index.setId(comment.getId());
        index.setArticleId(comment.getArticleId());
        index.setArticleTitle(comment.getArticleTitle());
        index.setUserId(comment.getUserId());
        index.setNickname(comment.getNickname());
        index.setContent(comment.getContent());
        index.setStatus(comment.getStatus().getCode());
        index.setCreateTime(comment.getCreateTime());
        return index;
    }
}