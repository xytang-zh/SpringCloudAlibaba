package com.xytang.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.auth.entity.AuthUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 认证用用户查询 Mapper（CRUD 在 system 服务维护，本模块仅认证场景读写）。
 */
@Mapper
public interface AuthUserMapper extends BaseMapper<AuthUser> {

    /**
     * 查询用户角色 code 列表（单角色 + 等级继承，与 system 侧 RoleMapper 对齐）。
     *
     * @param userId 用户 ID
     * @return 角色 code 列表（super_admin 返回 [super_admin, admin, user]；user 返回 [user]）
     */
    @Select("SELECT r.role_code FROM system_role r "
            + "JOIN system_user u ON u.id = #{userId} "
            + "JOIN system_role ur ON ur.id = u.role_id "
            + "WHERE r.permission_level <= ur.permission_level "
            + "AND r.deleted = 0 AND ur.deleted = 0")
    List<String> selectRoleCodesByUserId(@Param("userId") Long userId);

    /**
     * 查询默认注册角色（user）ID。
     *
     * @return 角色 ID；未配置返回 null
     */
    @Select("SELECT id FROM system_role WHERE role_code = 'user' AND deleted = 0 LIMIT 1")
    Long selectUserRoleId();
}
