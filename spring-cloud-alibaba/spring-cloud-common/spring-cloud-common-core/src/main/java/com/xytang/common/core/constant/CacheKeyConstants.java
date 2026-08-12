package com.xytang.common.core.constant;

/**
 * 缓存 Key 规范（对齐 data-model.md §6）
 *
 * <p>所有 Redis Key 必须以 {@code spring-cloud:{service}:{biz}:{id}} 格式，避免冲突。
 */
public final class CacheKeyConstants {

    private CacheKeyConstants() {
    }

    /** Key 前缀根：{@code spring-cloud:{service}:{biz}:{id}} */
    public static final String PREFIX = "spring-cloud";

    /** 用户权限码缓存（auth:{userId} → 权限码列表，TTL 30min） */
    public static final String USER_PERMS = PREFIX + ":auth:user:perms:";
    /** 用户角色码缓存（auth:{userId} → 角色码列表） */
    public static final String USER_ROLES = PREFIX + ":auth:user:roles:";
    /** 字典数据缓存（system:dict:{type}） */
    public static final String DICT = PREFIX + ":system:dict:";
    /** 参数/配置缓存（system:param:{key}） */
    public static final String PARAM = PREFIX + ":system:param:";
    /** 分布式锁前缀（lock:{resourceType}:{id}，由 common-redis 的 @DistributedLock 消费） */
    public static final String LOCK = "lock:";

    /** Sa-Token 登录会话缓存（Redis DAO 的 token→loginId 拼接前缀） */
    public static final String SA_TOKEN_LOGIN = "satoken:login:token:";
    /** Sa-Token SSO 票据缓存（授权码，一次性消费） */
    public static final String SA_SSO_TICKET = "sa:sso:ticket:";

    /** 登录失败计数 Key 前缀：auth:login:fail:{username}（auth 风控计数与 system 解锁共同消费） */
    public static final String LOGIN_FAIL_PREFIX = "auth:login:fail:";
    /** 登录锁定标记 Key 前缀：auth:login:lock:{username}（auth 风控锁定与 system 解锁共同消费） */
    public static final String LOGIN_LOCK_PREFIX = "auth:login:lock:";
}
