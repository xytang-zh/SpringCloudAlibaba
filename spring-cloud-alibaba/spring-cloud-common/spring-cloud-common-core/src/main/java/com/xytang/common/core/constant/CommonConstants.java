package com.xytang.common.core.constant;

/**
 * 通用常量
 */
public final class CommonConstants {

    private CommonConstants() {
    }

    public static final String SUPER_ADMIN_ROLE_CODE = "super_admin";

    /**
     * 超级管理员保留登录 ID（0）。
     *
     * <p>火花 ID 恒为正大数,0 不会与任何 {@code sys_user.id} 冲突,可安全作为
     * "不落库超管"(凭据由 Nacos 配置驱动)的固定 loginId。
     */
    public static final Long SUPER_ADMIN_ID = 0L;

    /** 超级管理员全权限通配符(Sa-Token 权限码,使所有 @SaCheckPermission/@SaCheckRole 放行) */
    public static final String SUPER_ADMIN_PERMS = "*:*:*";

    public static final int STATUS_DRAFT = 1;
    public static final int STATUS_NORMAL = 2;
    public static final int STATUS_DISABLED = 3;
    public static final int STATUS_LOCKED = 4;
    public static final int STATUS_DELETED = 5;

    public static final int DATA_SCOPE_ALL = 1;
    public static final int DATA_SCOPE_DEPT_AND_BELOW = 2;
    public static final int DATA_SCOPE_DEPT_ONLY = 3;
    public static final int DATA_SCOPE_SELF = 4;
    public static final int DATA_SCOPE_CUSTOM = 5;

    public static final int DEL_FLAG_NOT_DELETED = 0;
    public static final int DEL_FLAG_DELETED = 1;
}
