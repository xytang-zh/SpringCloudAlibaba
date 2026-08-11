package com.xytang.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.system.entity.Menu;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 菜单 Mapper。
 */
public interface MenuMapper extends BaseMapper<Menu> {

    /**
     * 按用户 ID 经「角色等级继承」查询其可见菜单（DIRECTORY 目录 + MENU 叶子）。
     *
     * <p>等级继承：用户经 system_user.role_id 得到自身角色等级 L，可见菜单为所有
     * 角色等级 ≤ L 的角色（经 system_role_menu 绑定）菜单的并集，即高等级自动含低等级。
     *
     * @param userId 当前登录用户 ID
     * @return 该用户可见的菜单列表（仅 DIRECTORY/MENU，不含 BUTTON 权限点）
     */
    @Select("SELECT DISTINCT m.* FROM system_menu m "
            + "JOIN system_role_menu rm ON m.id = rm.menu_id "
            + "JOIN system_role r ON rm.role_id = r.id "
            + "JOIN system_user u ON u.id = #{userId} "
            + "JOIN system_role ur ON ur.id = u.role_id "
            + "WHERE r.permission_level <= ur.permission_level "
            + "AND m.menu_type IN ('DIRECTORY', 'MENU') "
            + "AND m.visible = 'SHOW' AND m.status = 'NORMAL' AND m.deleted = 0 "
            + "AND r.deleted = 0 AND ur.deleted = 0 "
            + "ORDER BY m.parent_id ASC, m.sort ASC")
    List<Menu> selectByUserId(@Param("userId") Long userId);

    /**
     * 按用户 ID 经「角色等级继承」查询其按钮级权限点（menu_type='BUTTON' 的 perms）。
     *
     * <p>供 {@code UserRpcService.getPermissionCodes} 使用；高等级角色自动包含低等级角色的权限点。
     *
     * @param userId 当前登录用户 ID
     * @return 权限点列表（至多一条记录对应一个 perms），无按钮权限时返回空列表
     */
    @Select("SELECT DISTINCT m.perms FROM system_menu m "
            + "JOIN system_role_menu rm ON m.id = rm.menu_id "
            + "JOIN system_role r ON rm.role_id = r.id "
            + "JOIN system_user u ON u.id = #{userId} "
            + "JOIN system_role ur ON ur.id = u.role_id "
            + "WHERE r.permission_level <= ur.permission_level "
            + "AND m.menu_type = 'BUTTON' "
            + "AND m.deleted = 0 AND m.status = 'NORMAL' "
            + "AND m.perms IS NOT NULL AND m.perms <> '' "
            + "AND r.deleted = 0 AND ur.deleted = 0")
    List<String> selectPermsByUserId(@Param("userId") Long userId);
}