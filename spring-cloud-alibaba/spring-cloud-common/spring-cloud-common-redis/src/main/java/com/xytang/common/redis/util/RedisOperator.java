package com.xytang.common.redis.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.NonTransientDataAccessException;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Redis 字符串/集合/集合扫描统一操作工具（单点异常降级封装）。
 *
 * <p>所有方法均对 {@link NonTransientDataAccessException}（Spring DAO 非瞬态数据访问异常超类，
 * 覆盖 Redis 连接失败、序列化异常、查询超时、RedisSystemException 等全范围）做统一降级处理：
 * 写操作失败仅记录 warn 日志不抛异常，读操作失败返回空值/默认值，保障业务主流程（DB/RPC）不中断。
 *
 * <p>与后端三条红线对齐：
 * <pre>
 *   - 0 Autowired（字段注入禁用）：由 RequiredArgsConstructor + final 字段构造器注入
 *   - 0 throw RuntimeException：Redis 属辅助加速层，异常仅降级不抛出
 *   - 0 catch Exception/Throwable：仅捕获 NonTransientDataAccessException
 * </pre>
 *
 * <p>日志前缀统一 {@code [Redis]}，并附 op（操作名）、key、cause 三要素，便于运维聚合告警。
 *
 * @author sca-lab
 * @since 2026-08-12
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisOperator {

    /** scanKeys 单次默认扫描批次（100~500 推荐；<=0 退化为默认 200） */
    private static final int SCAN_BATCH_DEFAULT = 200;

    private final StringRedisTemplate stringRedisTemplate;

    // ================= String 基础操作 =================

    /**
     * 读取字符串键值。
     *
     * @param key 缓存 Key
     * @return 对应字符串；Key 不存在、或 Redis 访问失败返回 {@code null}
     */
    public String get(String key) {
        try {
            return stringRedisTemplate.opsForValue().get(key);
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=get key={} cause={}", key, re.getMessage());
            return null;
        }
    }

    /**
     * 写入字符串键值（无 TTL，谨慎长期使用避免陈旧 Key）。
     *
     * @param key   缓存 Key
     * @param value 字符串值
     */
    public void set(String key, String value) {
        try {
            stringRedisTemplate.opsForValue().set(key, value);
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=set key={} cause={}", key, re.getMessage());
        }
    }

    /**
     * 写入字符串键值 + 基于 {@link Duration} 的过期时间。
     *
     * @param key      缓存 Key
     * @param value    字符串值
     * @param duration 过期时长（非正数退化为无 TTL，调用方应自行校验）
     */
    public void set(String key, String value, Duration duration) {
        try {
            if (duration == null || duration.isZero() || duration.isNegative()) {
                stringRedisTemplate.opsForValue().set(key, value);
            } else {
                stringRedisTemplate.opsForValue().set(key, value, duration);
            }
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=set(Duration) key={} duration={} cause={}", key, duration, re.getMessage());
        }
    }

    /**
     * 写入字符串键值 + 基于 {@link TimeUnit} 的过期时间。
     *
     * @param key  缓存 Key
     * @param value 字符串值
     * @param ttl   过期时长（非正数退化为无 TTL）
     * @param unit  时间单位
     */
    public void set(String key, String value, long ttl, TimeUnit unit) {
        try {
            if (unit == null || ttl <= 0L) {
                stringRedisTemplate.opsForValue().set(key, value);
            } else {
                stringRedisTemplate.opsForValue().set(key, value, ttl, unit);
            }
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=set(TimeUnit) key={} ttl={} unit={} cause={}", key, ttl, unit, re.getMessage());
        }
    }

    /**
     * 原子读取并删除字符串键（常用于计数 Flush 一次性消费）。
     *
     * @param key 缓存 Key
     * @return 读取值；Key 不存在或 Redis 访问失败返回 {@code null}
     */
    public String getAndDelete(String key) {
        try {
            return stringRedisTemplate.opsForValue().getAndDelete(key);
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=getAndDelete key={} cause={}", key, re.getMessage());
            return null;
        }
    }

    /**
     * 自增 1。
     *
     * @param key 计数 Key
     * @return 自增后的值；Redis 访问失败返回 {@code 0L}
     */
    public long increment(String key) {
        try {
            Long v = stringRedisTemplate.opsForValue().increment(key);
            return v == null ? 0L : v;
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=increment key={} cause={}", key, re.getMessage());
            return 0L;
        }
    }

    /**
     * 自减 1。
     *
     * @param key 计数 Key
     * @return 自减后的值；Redis 访问失败返回 {@code 0L}
     */
    public long decrement(String key) {
        try {
            Long v = stringRedisTemplate.opsForValue().decrement(key);
            return v == null ? 0L : v;
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=decrement key={} cause={}", key, re.getMessage());
            return 0L;
        }
    }

    /**
     * 判断 Key 是否存在。
     *
     * @param key 缓存 Key
     * @return true 存在；false 不存在或 Redis 访问失败（调用方视为可继续 DB/RPC 回源）
     */
    public boolean hasKey(String key) {
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.hasKey(key));
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=hasKey key={} cause={}", key, re.getMessage());
            return false;
        }
    }

    /**
     * 删除单个 Key（多个 Key 请用 {@link #delete(Iterable)} 批量，减少网络往返）。
     *
     * @param key 缓存 Key
     */
    public void delete(String key) {
        try {
            stringRedisTemplate.delete(key);
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=delete key={} cause={}", key, re.getMessage());
        }
    }

    /**
     * 批量删除一组 Key。
     *
     * @param keys 待删除 Key 集合；null/空集合直接返回
     */
    public void delete(Iterable<String> keys) {
        if (keys == null || !keys.iterator().hasNext()) {
            return;
        }
        try {
            List<String> list = new ArrayList<>();
            keys.forEach(list::add);
            if (!CollectionUtils.isEmpty(list)) {
                stringRedisTemplate.delete(list);
            }
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=delete(batch) size={} cause={}", keys, re.getMessage());
        }
    }

    /**
     * 设置过期时间（TimeUnit 形式）。
     *
     * @param key  缓存 Key
     * @param ttl  过期时长（<=0 不设）
     * @param unit 时间单位
     * @return 设置成功或失败均不中断主流程；失败仅返回 {@code false}
     */
    public boolean expire(String key, long ttl, TimeUnit unit) {
        if (unit == null || ttl <= 0L) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.expire(key, ttl, unit));
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=expire(TimeUnit) key={} ttl={} unit={} cause={}", key, ttl, unit, re.getMessage());
            return false;
        }
    }

    /**
     * 设置过期时间（Duration 形式）。
     *
     * @param key      缓存 Key
     * @param duration 过期时长（null/0/负数返回 false，不执行）
     * @return 是否成功；失败返回 false
     */
    public boolean expire(String key, Duration duration) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.expire(key, duration));
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=expire(Duration) key={} duration={} cause={}", key, duration, re.getMessage());
            return false;
        }
    }

    /**
     * Set 集合增加成员。
     *
     * @param key    集合 Key
     * @param values 新增成员数组
     * @return 新增成功成员数；失败返回 0
     */
    public long sAdd(String key, String... values) {
        if (values == null || values.length == 0) {
            return 0L;
        }
        try {
            Long v = stringRedisTemplate.opsForSet().add(key, values);
            return v == null ? 0L : v;
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=sAdd key={} size={} cause={}", key, values.length, re.getMessage());
            return 0L;
        }
    }

    /**
     * Set 集合移除成员。
     *
     * @param key    集合 Key
     * @param values 移除成员数组
     * @return 成功移除成员数；失败返回 0
     */
    public long sRemove(String key, Object... values) {
        if (values == null || values.length == 0) {
            return 0L;
        }
        try {
            Long v = stringRedisTemplate.opsForSet().remove(key, values);
            return v == null ? 0L : v;
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=sRemove key={} size={} cause={}", key, values.length, re.getMessage());
            return 0L;
        }
    }

    /**
     * Set 集合全部成员读取。
     *
     * @param key 集合 Key
     * @return 成员集合；Key 不存在或 Redis 访问失败返回空集合（不可变）
     */
    public Set<String> sMembers(String key) {
        try {
            Set<String> members = stringRedisTemplate.opsForSet().members(key);
            return members == null ? Collections.emptySet() : members;
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=sMembers key={} cause={}", key, re.getMessage());
            return Collections.emptySet();
        }
    }

    /**
     * 基于 SCAN 的匹配 Key 扫描（避免 KEYS * 阻塞单线程 Redis）。
     *
     * @param pattern 匹配模式（如 {@code spring-cloud:article:views:*}）
     * @param limit   单批次扫描大小（建议 100-500；<=0 默认 200）
     * @return 匹配到的 Key 列表；扫描失败返回空集合（Job 可跳过本次）
     */
    public List<String> scanKeys(String pattern, int limit) {
        int batch = limit <= 0 ? SCAN_BATCH_DEFAULT : limit;
        String patternSafe = pattern == null ? "*" : pattern;
        try {
            return stringRedisTemplate.execute((RedisCallback<List<String>>) connection -> {
                List<String> result = new ArrayList<>();
                ScanOptions options = ScanOptions.scanOptions().match(patternSafe).count(batch).build();
                try (Cursor<byte[]> cursor = connection.scan(options)) {
                    while (cursor.hasNext()) {
                        byte[] bytes = cursor.next();
                        if (bytes != null) {
                            result.add(new String(bytes, StandardCharsets.UTF_8));
                        }
                    }
                }
                return result;
            });
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=scanKeys pattern={} batch={} cause={}", patternSafe, batch, re.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * 执行自定义 RedisCallback，异常同样降级。
     *
     * @param action   自定义回调（不可为 null）
     * @param fallback 失败时返回默认值
     * @param <T>      返回类型
     * @return 回调结果或 fallback
     */
    public <T> T execute(RedisCallback<T> action, T fallback) {
        if (action == null) {
            return fallback;
        }
        try {
            T res = stringRedisTemplate.execute(action);
            return res == null ? fallback : res;
        } catch (NonTransientDataAccessException re) {
            log.warn("[Redis] op=execute callback cause={}", re.getMessage());
            return fallback;
        }
    }
}
