package com.xytang.common.satoken.stp;

import cn.dev33.satoken.stp.StpInterface;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.json.JSONUtil;
import com.xytang.common.core.constant.CacheKeyConstants;
import com.xytang.common.core.constant.CommonConstants;
import com.xytang.common.dubbo.UserRpcService;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

/**
 * Sa-Token 权限/角色查询实现（对齐 spring-cloud-alibaba/CLAUDE.md §11.6 + data-model.md §6 缓存 Key）。
 *
 * <p>超管（loginId=0，Nacos 配置驱动不落库）返回通配符快捷放行；
 * 非超管通过 {@link UserRpcService}（Dubbo）调用 system 服务获取真实角色/权限，
 * 结果缓存到 Redis（Key {@code spring-cloud:auth:user:roles:{userId}} /
 * {@code spring-cloud:auth:user:perms:{userId}}，TTL 30 分钟 ±10% 随机）。
 *
 * <p>system 服务未启动或 RPC 超时：降级返回空列表并记录 WARN，不阻断登录与请求。
 */
@Slf4j
@Component
public class StpInterfaceImpl implements StpInterface {

    /** 角色/权限缓存 TTL 基准（秒）：30 分钟 */
    private static final long CACHE_TTL_BASE = 1800L;

    /** TTL 随机浮动范围（秒）：±10% 防缓存雪崩 */
    private static final long CACHE_TTL_JITTER = 180L;

    /** Dubbo 引用（Dubbo 官方字段注入惯例，非 Autowired；check=false：system 未启动不阻塞本服务启动） */
    @DubboReference(check = false, timeout = 3000)
    private UserRpcService userRpcService;

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 构造器注入 RedisTemplate（缓存角色/权限结果）。
     *
     * @param stringRedisTemplate Redis 字符串模板
     */
    public StpInterfaceImpl(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 查询用户权限码列表（供 @SaCheckPermission 校验）。
     *
     * @param loginId   登录标识（用户 ID）
     * @param loginType 登录类型（Sa-Token 多账号体系区分用）
     * @return 权限码列表（如 system:user:create）
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        // 超管（loginId=0，Nacos 配置驱动不落库）：返回全权限通配符，所有 @SaCheckPermission 放行
        if (isSuperAdmin(loginId)) {
            return List.of(CommonConstants.SUPER_ADMIN_PERMS);
        }
        // 防御：loginId 为空时按无权限处理，避免 NumberFormatException
        if (loginId == null) {
            return Collections.emptyList();
        }
        Long userId = Long.valueOf(String.valueOf(loginId));
        return getCachedOrRpc(CacheKeyConstants.USER_PERMS + userId, userId, true);
    }

    /**
     * 查询用户角色列表（供 @SaCheckRole 校验）。
     *
     * @param loginId   登录标识（用户 ID）
     * @param loginType 登录类型（Sa-Token 多账号体系区分用）
     * @return 角色编码列表（如 super_admin）
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        // 超管（loginId=0，Nacos 配置驱动不落库）：返回 super_admin 角色，所有 @SaCheckRole 放行
        if (isSuperAdmin(loginId)) {
            return List.of(CommonConstants.SUPER_ADMIN_ROLE_CODE);
        }
        // 防御：loginId 为空时按无角色处理，避免 NumberFormatException
        if (loginId == null) {
            return Collections.emptyList();
        }
        Long userId = Long.valueOf(String.valueOf(loginId));
        return getCachedOrRpc(CacheKeyConstants.USER_ROLES + userId, userId, false);
    }

    /**
     * 读取缓存；未命中则 Dubbo 回源并回填缓存（空结果也缓存，防穿透）。
     *
     * @param key          缓存 Key（含 userId）
     * @param userId       用户 ID
     * @param isPermission true 查权限点，false 查角色码
     * @return 角色码或权限点列表
     */
    private List<String> getCachedOrRpc(String key, Long userId, boolean isPermission) {
        // 1. 缓存命中直接返回
        String cached = stringRedisTemplate.opsForValue().get(key);
        if (cached != null) {
            return JSONUtil.toList(cached, String.class);
        }
        // 2. 缓存未命中 → Dubbo 回源
        List<String> result;
        try {
            result = isPermission ? userRpcService.getPermissionCodes(userId) : userRpcService.getRoleCodes(userId);
        } catch (RpcException e) {
            // system 未启动或调用超时：降级为空列表并告警，不阻断登录与请求
            log.warn("用户权限/角色 RPC 查询失败，降级为空列表，userId={}, keyPrefix={}", userId, key, e);
            return Collections.emptyList();
        }
        // 3. 回填缓存（TTL 30 分钟 ±10% 随机，防缓存雪崩与穿透）
        long ttl = CACHE_TTL_BASE + RandomUtil.randomLong(-CACHE_TTL_JITTER, CACHE_TTL_JITTER + 1);
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(result), Duration.ofSeconds(ttl));
        return result;
    }

    /**
     * 判断 loginId 是否为超级管理员（固定保留 ID，见 {@link CommonConstants#SUPER_ADMIN_ID}）。
     *
     * @param loginId Sa-Token 登录标识（用户 ID）
     * @return true 表示口令为超级管理员
     */
    private boolean isSuperAdmin(Object loginId) {
        return loginId != null
                && CommonConstants.SUPER_ADMIN_ID.toString().equals(String.valueOf(loginId));
    }
}