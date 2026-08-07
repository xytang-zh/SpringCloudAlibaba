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
     * 按用户 ID 查询其角色码列表（供 UserRpcService 权限查询使用）。
     *
     * <p>通过 sys_user_role 关联 sys_role，过滤已逻辑删除的角色（deleted=0）。
     *
     * @param userId 用户 ID
     * @return 角色码列表（如 ADMIN / AUTHOR / USER），无角色时返回空列表
     */
    @Select("SELECT r.role_code FROM sys_role r "
            + "JOIN sys_user_role ur ON r.id = ur.role_id "
            + "WHERE ur.user_id = #{userId} AND r.deleted = 0")
    List<String> selectRoleCodesByUserId(@Param("userId") Long userId);
}
