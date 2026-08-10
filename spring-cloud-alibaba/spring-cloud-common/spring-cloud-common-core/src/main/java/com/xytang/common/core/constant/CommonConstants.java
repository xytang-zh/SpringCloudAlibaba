package com.xytang.common.core.constant;

/**
 * 通用常量
 */
public final class CommonConstants {

    private CommonConstants() {
    }

    public static final String SUPER_ADMIN_ROLE_CODE = "super_admin";

    /** 内置角色 ID（与 system_role 表种子数据对齐，单角色模型下用户 role_id 引用） */
    public static final Long SUPER_ADMIN_ROLE_ID = 1L;
    public static final Long ADMIN_ROLE_ID = 2L;
    public static final Long USER_ROLE_ID = 3L;

    /** 内置角色权限等级（高等级自动包含低等级全部权限） */
    public static final int PERMISSION_LEVEL_SUPER_ADMIN = 999;
    public static final int PERMISSION_LEVEL_ADMIN = 99;
    public static final int PERMISSION_LEVEL_USER = 10;

    /**
     * 超级管理员保留登录 ID（0）。
     *
     * @deprecated 超管已迁移为数据库用户（root 关联 super_admin 角色），不再使用固定 ID 识别超管；
     * 本常量保留仅为兼容历史引用，无业务使用。超管判定请基于 {@link #SUPER_ADMIN_ROLE_CODE}。
     */
    @Deprecated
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
