package com.xytang.common.core.constant;

/**
 * 通用常量
 */
public final class CommonConstants {

    private CommonConstants() {
    }

    /** 超级管理员角色码（种子里 root 关联此角色，权限等级 999） */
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

    /** 内容/账号状态：草稿 */
    public static final int STATUS_DRAFT = 1;
    /** 内容/账号状态：正常（已发布/启用） */
    public static final int STATUS_NORMAL = 2;
    /** 内容/账号状态：禁用 */
    public static final int STATUS_DISABLED = 3;
    /** 内容/账号状态：锁定（登录失败超限） */
    public static final int STATUS_LOCKED = 4;
    /** 内容/账号状态：删除（物理/逻辑标记） */
    public static final int STATUS_DELETED = 5;

    /** 数据权限范围：全部 */
    public static final int DATA_SCOPE_ALL = 1;
    /** 数据权限范围：本部门及以下 */
    public static final int DATA_SCOPE_DEPT_AND_BELOW = 2;
    /** 数据权限范围：仅本部门 */
    public static final int DATA_SCOPE_DEPT_ONLY = 3;
    /** 数据权限范围：仅本人 */
    public static final int DATA_SCOPE_SELF = 4;
    /** 数据权限范围：自定义（经 sys_role_dept 关联） */
    public static final int DATA_SCOPE_CUSTOM = 5;

    /** 逻辑删除标记：未删除 */
    public static final int DEL_FLAG_NOT_DELETED = 0;
    /** 逻辑删除标记：已删除 */
    public static final int DEL_FLAG_DELETED = 1;
}
