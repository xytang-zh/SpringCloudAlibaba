package com.xytang.auth.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.xytang.auth.constant.AuthConstants;
import com.xytang.auth.entity.AuthUser;
import com.xytang.auth.mapper.AuthUserMapper;
import com.xytang.auth.service.LoginRiskService;
import com.xytang.common.core.constant.CacheKeyConstants;
import com.xytang.common.core.exception.AccountLockedException;
import com.xytang.common.redis.util.RedisOperator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 登录风控：失败计数、账号锁定、IP 黑名单。
 *
 * <p>锁定状态除 Redis 权威判定外，同步落库 system_user（fail_count/lock_until），
 * 供管理端展示真实锁定截止时间；落库失败仅告警不阻断登录。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LoginRiskServiceImpl implements LoginRiskService {

    private static final int SECONDS_PER_MINUTE = 60;

    private final RedisOperator redisOperator;
    private final AuthUserMapper authUserMapper;

    /**
     * 校验账号是否被锁定；已锁定则抛 {@link AccountLockedException}（含剩余分钟数）。
     *
     * @param username 登录账号
     */
    @Override
    public void assertNotLocked(String username) {
        String lockKey = CacheKeyConstants.LOGIN_LOCK_PREFIX + username;
        String locked = redisOperator.get(lockKey);
        if (locked != null) {
            // RedisOperator 无 getExpire，经 execute 回调读 TTL（秒）；Redis 故障降级返回 -1 视为 0 分钟
            Long ttl = redisOperator.execute(
                    (RedisCallback<Long>) connection -> connection.ttl(lockKey.getBytes(StandardCharsets.UTF_8)),
                    -1L);
            log.warn("[LoginRisk] account locked: username={} ttlSec={}", username, ttl);
            throw new AccountLockedException("账号已锁定，请 "
                + (ttl == null ? 0 : (ttl + SECONDS_PER_MINUTE) / SECONDS_PER_MINUTE) + " 分钟后重试");
        }
    }

    /**
     * 记录一次登录失败：计数 +1（首次设置 TTL 窗口），达到阈值写入锁定标记（默认 15 分钟）。
     *
     * <p>Redis 故障时 {@link RedisOperator} 统一降级（计数返回 0、写失败仅告警），
     * 按「缓存故障不雪崩」原则放行登录，不因风控计数失败阻断主流程。</p>
     *
     * @param username 登录账号
     */
    @Override
    public void recordFailure(String username) {
        String failKey = CacheKeyConstants.LOGIN_FAIL_PREFIX + username;
        // 1. 失败计数 +1；首次失败时设置 TTL，保证计数窗口期内有效
        long count = redisOperator.increment(failKey);
        if (count == 1L) {
            redisOperator.expire(failKey, Duration.ofMinutes(AuthConstants.LOGIN_LOCK_MINUTES));
        }
        // 2. 达到阈值则写入锁定标记（与计数同 TTL，锁定 15 分钟）
        if (count >= AuthConstants.LOGIN_MAX_FAIL_COUNT) {
            String lockKey = CacheKeyConstants.LOGIN_LOCK_PREFIX + username;
            redisOperator.set(lockKey, "1",
                    Duration.ofMinutes(AuthConstants.LOGIN_LOCK_MINUTES));
            log.warn("[LoginRisk] account locked by failures: username={} count={}", username, count);
        }
        // 3. 同步落库：每次失败更新失败计数，达到阈值另写入锁定截止时间
        LocalDateTime lockUntil = (count >= AuthConstants.LOGIN_MAX_FAIL_COUNT)
                ? LocalDateTime.now().plusMinutes(AuthConstants.LOGIN_LOCK_MINUTES)
                : null;
        persistLockState(username, (int) count, lockUntil);
    }

    /**
     * 登录成功时清除失败计数与锁定标记（避免业务只改 Key 名留下陈旧锁）。
     *
     * @param username 登录账号
     */
    @Override
    public void clearFailure(String username) {
        redisOperator.delete(CacheKeyConstants.LOGIN_FAIL_PREFIX + username);
        redisOperator.delete(CacheKeyConstants.LOGIN_LOCK_PREFIX + username);
        // 同步清空落库锁定状态与失败计数
        persistLockState(username, 0, null);
    }

    /**
     * 将登录风控锁定状态同步到 system_user 表（管理端展示锁定截止时间用）。
     *
     * @param username  登录账号
     * @param failCount 当前失败计数（登录成功/解锁传 0）
     * @param lockUntil 锁定截止时间（null 表示未锁定或解除锁定）
     */
    private void persistLockState(String username, int failCount, LocalDateTime lockUntil) {
        try {
            authUserMapper.update(null, new LambdaUpdateWrapper<AuthUser>()
                    .eq(AuthUser::getUsername, username)
                    .set(AuthUser::getFailCount, failCount)
                    .set(AuthUser::getLockUntil, lockUntil));
        } catch (DataAccessException e) {
            // 落库仅为管理端展示，失败不阻断登录（Redis 仍为锁定判定权威）
            log.warn("[LoginRisk] 锁定状态落库失败，username={}", username, e);
        }
    }
}
