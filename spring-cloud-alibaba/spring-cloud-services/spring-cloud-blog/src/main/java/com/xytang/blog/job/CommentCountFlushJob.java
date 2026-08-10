package com.xytang.blog.job;

import com.xytang.blog.mapper.ArticleMapper;
import com.xytang.common.redis.annotation.DistributedLock;
import com.xytang.common.xxljob.util.JobLogUtil;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 文章评论数回写任务（XXL-JOB Handler：commentCountFlushHandler）。
 *
 * <p>合并后评论在 PG 库、文章在 MySQL 库，跨库无法本地事务，评论数改为 Redis 计数：
 * 评论创建时 INCR、删除 DECR（基数回填 MySQL 存量），文章详情读 Redis。本任务定时将 Redis 评论数
 * 绝对值批量回写覆盖 MySQL {@code blog_article.comments}（列表页/热度排序依赖该字段）。
 * 用 {@code SCAN}（非 {@code KEYS}，大数据量安全）遍历 {@code spring-cloud:blog:comment:count:*} Key，
 * 对每个 Key 用 {@code getAndDelete} 原子取走绝对值后覆盖写库；单篇加分布式锁防多实例并发。
 * cron 建议每 10 分钟。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CommentCountFlushJob {

    /** 评论数 Redis 计数 Key 前缀（与 ArticleServiceImpl/COMMENT_COUNT_KEY_PREFIX 对齐） */
    private static final String COMMENT_COUNT_KEY_PREFIX = "spring-cloud:blog:comment:count:";

    /** 单次 SCAN 游标批量大小 */
    private static final int SCAN_BATCH = 100;

    private final StringRedisTemplate stringRedisTemplate;
    private final ArticleMapper articleMapper;

    /**
     * 回写入口：SCAN 遍历评论数计数 Key，逐篇带锁覆盖写回 MySQL。
     */
    @XxlJob("commentCountFlushHandler")
    public void flush() {
        List<String> keys = scanCommentCountKeys();
        if (keys.isEmpty()) {
            JobLogUtil.info("[comment-count-flush] 无待回写的评论数 Key，本次跳过");
            return;
        }
        JobLogUtil.info("[comment-count-flush] 发现 {} 个评论数 Key，开始回写", keys.size());
        int flushed = 0;
        for (String key : keys) {
            if (flushOne(key)) {
                flushed = flushed + 1;
            }
        }
        JobLogUtil.info("[comment-count-flush] 回写完成，成功 {} / {} 篇", flushed, keys.size());
    }

    /**
     * 单篇回写：getAndDelete 原子取走 Redis 绝对值 → 覆盖 UPDATE blog_article.comments。
     * 分布式锁保证同一文章不并发重复回写（Redis 值被取走后重复回写无害，但避免与计数竞态）。
     *
     * @param key 评论数计数 Key（spring-cloud:blog:comment:count:{id}）
     * @return 是否回写了计数
     */
    @DistributedLock(key = "'spring-cloud:blog:comment:count:flush:' + #key", waitTime = 3, leaseTime = 30)
    public boolean flushOne(String key) {
        String rawCount = stringRedisTemplate.opsForValue().getAndDelete(key);
        if (rawCount == null) {
            return false;
        }
        long count = parseCount(rawCount);
        if (count < 0L) {
            return false;
        }
        Long articleId = extractArticleId(key);
        if (articleId == null) {
            JobLogUtil.warn("[comment-count-flush] 无法解析计数 Key 中的文章 ID，跳过 key={}", key);
            return false;
        }
        int affected = articleMapper.updateCommentsCount(articleId, count);
        JobLogUtil.info("[comment-count-flush] 文章 {} 评论数回写 ={}（影响 {} 行）", articleId, count, affected);
        return true;
    }

    /**
     * 用 SCAN 遍历评论数计数 Key（避免 KEYS 阻塞）。
     *
     * @return 匹配前缀的 Key 列表
     */
    private List<String> scanCommentCountKeys() {
        List<String> keys = new ArrayList<>();
        stringRedisTemplate.execute((RedisCallback<Void>) connection -> {
            collectKeys(connection, keys);
            return null;
        });
        return keys;
    }

    /**
     * 游标遍历并收集 Key。
     *
     * @param connection Redis 连接
     * @param keys       收集目标
     */
    private void collectKeys(RedisConnection connection, List<String> keys) {
        ScanOptions options = ScanOptions.scanOptions()
                .match(COMMENT_COUNT_KEY_PREFIX + "*")
                .count(SCAN_BATCH)
                .build();
        try (Cursor<byte[]> cursor = connection.scan(options)) {
            while (cursor.hasNext()) {
                keys.add(new String(cursor.next()));
            }
        }
    }

    /**
     * 从计数 Key 中解析文章 ID。
     *
     * @param key 计数 Key
     * @return 文章 ID；解析失败返回 null
     */
    private Long extractArticleId(String key) {
        try {
            return Long.valueOf(key.substring(COMMENT_COUNT_KEY_PREFIX.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 解析 Redis 评论数字符串为 long（异常时按 -1 处理，跳过脏数据不中断任务）。
     *
     * @param rawCount 原始字符串评论数
     * @return 解析后的评论数（解析失败返回 -1）
     */
    private long parseCount(String rawCount) {
        try {
            return Long.parseLong(rawCount);
        } catch (NumberFormatException e) {
            JobLogUtil.warn("[comment-count-flush] 无法解析评论数，忽略 value={}", rawCount);
            return -1L;
        }
    }
}