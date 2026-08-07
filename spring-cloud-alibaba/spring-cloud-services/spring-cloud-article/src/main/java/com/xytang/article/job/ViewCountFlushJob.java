package com.xytang.article.job;

import com.xytang.article.mapper.ArticleMapper;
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
 * 文章阅读量回写任务（XXL-JOB Handler：viewCountFlushHandler）。
 *
 * <p>阅读量在 {@code detail()} 中走 Redis 缓冲（INCR），本任务定时将 Redis 增量批量回写 MySQL：
 * 用 {@code SCAN}（而非 {@code KEYS}，大数据量安全）遍历 {@code spring-cloud:article:views:*} 计数 Key，
 * 对每个 Key 用 {@code getAndDelete} 原子取走增量并刷新到 {@code t_article.views}。
 * 单篇回写用 {@link DistributedLock} 防多实例并发重复回写（避免计数翻倍）。cron 建议每 10 分钟。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ViewCountFlushJob {

    /** 阅读量 Redis 计数 Key 前缀（与 ArticleServiceImpl.VIEWS_KEY_PREFIX 对齐） */
    private static final String VIEWS_KEY_PREFIX = "spring-cloud:article:views:";

    /** 单次 SCAN 游标批量大小 */
    private static final int SCAN_BATCH = 100;

    private final StringRedisTemplate stringRedisTemplate;
    private final ArticleMapper articleMapper;

    /**
     * 回写入口：SCAN 遍历计数 Key，逐篇带回写锁 flush 到 MySQL。
     */
    @XxlJob("viewCountFlushHandler")
    public void flush() {
        List<String> keys = scanViewKeys();
        if (keys.isEmpty()) {
            JobLogUtil.info("[views-flush] 无待回写的阅读量增量，本次跳过");
            return;
        }
        JobLogUtil.info("[views-flush] 发现 {} 个阅读量计数 Key，开始回写", keys.size());
        int flushed = 0;
        for (String key : keys) {
            if (flushOne(key)) {
                flushed = flushed + 1;
            }
        }
        JobLogUtil.info("[views-flush] 回写完成，成功 {} / {} 篇", flushed, keys.size());
    }

    /**
     * 单篇回写：getAndDelete 原子取走增量 → UPDATE t_article.views。
     * 分布式锁保证同一文章不并发重复回写。
     *
     * @param key  阅读量计数 Key（spring-cloud:article:views:{id}）
     * @return 是否回写了增量
     */
    @DistributedLock(key = "'spring-cloud:article:views:flush:' + #key", waitTime = 3, leaseTime = 30)
    public boolean flushOne(String key) {
        String rawDelta = stringRedisTemplate.opsForValue().getAndDelete(key);
        if (rawDelta == null) {
            return false;
        }
        long delta = parseDelta(rawDelta);
        if (delta <= 0L) {
            return false;
        }
        Long articleId = extractArticleId(key);
        if (articleId == null) {
            JobLogUtil.warn("[views-flush] 无法解析计数 Key 中的文章 ID，跳过 key={}", key);
            return false;
        }
        int affected = articleMapper.addViews(articleId, delta);
        JobLogUtil.info("[views-flush] 文章 {} 阅读量回写 +{}（影响 {} 行）", articleId, delta, affected);
        return true;
    }

    /**
     * 用 SCAN 遍历阅读量计数 Key（避免 KEYS 阻塞）。
     *
     * @return 匹配前缀的 Key 列表
     */
    private List<String> scanViewKeys() {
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
        ScanOptions options = ScanOptions.scanOptions().match(VIEWS_KEY_PREFIX + "*").count(SCAN_BATCH).build();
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
            return Long.valueOf(key.substring(VIEWS_KEY_PREFIX.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 解析 Redis 计数增量字符串为 long（异常时按 0 处理，避免脏数据中断任务）。
     *
     * @param rawDelta 原始字符串增量
     * @return 解析后的增量
     */
    private long parseDelta(String rawDelta) {
        try {
            return Long.parseLong(rawDelta);
        } catch (NumberFormatException e) {
            JobLogUtil.warn("[views-flush] 无法解析阅读量增量，忽略 value={}", rawDelta);
            return 0L;
        }
    }
}