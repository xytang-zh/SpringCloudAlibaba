package com.xytang.common.satoken.cache;

import com.xytang.common.core.constant.CacheKeyConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.NonTransientDataAccessException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 用户角色/权限缓存清理组件（对齐 C-P0-02 缓存一致性问题）。
 *
 * <p>角色/菜单/用户角色发生变更时，主动删除 Redis 中已有的角色码/权限码缓存，
 * 避免 StpInterfaceImpl 的 30 分钟 TTL 窗口内产生脏读。
 *
 * <p>注意：禁止使用 {@code KEYS pattern} 命令扫描大 key，统一使用
 * {@code SCAN MATCH pattern COUNT 200} 分页遍历，避免生产集群阻塞。
 * 批量 key 使用一次性 {@code delete(Collection<String>)} 删除，减少 RTT。
 *
 * @see CacheKeyConstants#USER_ROLES 角色码缓存前缀
 * @see CacheKeyConstants#USER_PERMS 权限码缓存前缀
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PermissionCacheEvictor {

    /** SCAN COUNT 每页扫描数（过大影响 Redis，过小增加 RTT，200 为生产经验值）。 */
    private static final int SCAN_COUNT = 200;

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 清理单个用户的角色+权限缓存（用户被分配新角色/回收角色/重置密码/禁用/踢下线时调用）。
     *
     * @param userId 用户 ID
     */
    public void evictUser(Long userId) {
        if (userId == null) {
            return;
        }
        List<String> keys = List.of(
                CacheKeyConstants.USER_ROLES + userId,
                CacheKeyConstants.USER_PERMS + userId
        );
        try {
            stringRedisTemplate.delete(keys);
            log.debug("[PermissionCache] evictUser: userId={}", userId);
        } catch (RedisSystemException ex) {
            log.warn("[PermissionCache] evictUser 失败，userId={}", userId, ex);
        } catch (NonTransientDataAccessException ex) {
            log.warn("[PermissionCache] evictUser 失败（数据源异常），userId={}", userId, ex);
        }
    }

    /**
     * 清理全部用户的角色+权限缓存（角色/菜单 CRUD 调用）。
     *
     * <p>角色或菜单的任意一项变更会间接影响持有该角色/菜单权限的全部用户，
     * 无法低成本精确枚举受影响用户 ID，故当前 P0 粒度统一全量清理；
     * 后续 P1 可优化为「按角色 → 持有用户 ID」精确实时清理。
     */
    public void evictAllUsers() {
        for (String prefix : List.of(CacheKeyConstants.USER_ROLES, CacheKeyConstants.USER_PERMS)) {
            evictPrefix(prefix);
        }
    }

    /**
     * SCAN 遍历指定前缀并批量删除（内部方法，不对外暴露）。
     *
     * @param prefix Redis Key 前缀（来自 CacheKeyConstants）
     */
    private void evictPrefix(String prefix) {
        Set<String> keys = new HashSet<>();
        try (Cursor<String> cursor = stringRedisTemplate.scan(ScanOptions.scanOptions()
                .match(prefix + "*")
                .count(SCAN_COUNT)
                .build())) {
            cursor.forEachRemaining(keys::add);
        }
        if (keys.isEmpty()) {
            return;
        }
        try {
            stringRedisTemplate.delete(keys);
            log.info("[PermissionCache] evictPrefix: prefix={}, deleted={}", prefix, keys.size());
        } catch (RedisSystemException ex) {
            log.warn("[PermissionCache] evictPrefix 批量删除失败，prefix={}", prefix, ex);
        } catch (NonTransientDataAccessException ex) {
            log.warn("[PermissionCache] evictPrefix 批量删除失败（数据源异常），prefix={}", prefix, ex);
        }
    }
}
