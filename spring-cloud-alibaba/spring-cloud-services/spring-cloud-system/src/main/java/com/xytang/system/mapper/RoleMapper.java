package com.xytang.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.system.entity.Role;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 角色 Mapper。
 */
public interface RoleMapper extends BaseMapper<Role> {

    /**
     * 按用户 ID 经「角色等级继承」查询角色码列表（供 UserRpcService 权限查询使用）。
     *
     * <p>单角色 + 等级继承：用户经 system_user.role_id 得到自身角色，返回自身角色码及
     * 所有权限等级 ≤ 自身等级的角色码（高等级自动包含低等级），过滤逻辑删除角色。
     *
     * @param userId 用户 ID
     * @return 角色码列表（如 super_admin 返回 [super_admin, admin, user]；user 返回 [user]），无角色时返回空列表
     */
    @Select("SELECT r.role_code FROM system_role r "
            + "JOIN system_user u ON u.id = #{userId} "
            + "JOIN system_role ur ON ur.id = u.role_id "
            + "WHERE r.permission_level <= ur.permission_level "
            + "AND r.deleted = 0 AND ur.deleted = 0")
    List<String> selectRoleCodesByUserId(@Param("userId") Long userId);
}
