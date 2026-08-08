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
     * 按作用域查询可见菜单（menu_scope=1 首页公开 / 2 个人主页）。
     *
     * <p>按父菜单 ID + 排序号升序，保证树组装时分组内顺序正确。
     *
     * @param menuScope 菜单作用域（1=首页公开 2=个人主页）
     * @return 可见菜单列表
     */
    @Select("SELECT * FROM sys_menu WHERE menu_scope = #{menuScope} "
            + "AND menu_type IN (1, 2) "
            + "AND visible = 1 AND status = 2 AND deleted = 0 "
            + "ORDER BY parent_id ASC, sort ASC")
    List<Menu> selectByScope(@Param("menuScope") Integer menuScope);

    /**
     * 按用户 ID 经角色查询其被分配的个人主页菜单（menu_scope=2）。
     *
     * <p>链路：sys_user_role → sys_role_menu → sys_menu，过滤已删除/禁用/隐藏菜单。
     *
     * @param userId 当前登录用户 ID
     * @return 该用户可见的个人主页菜单列表
     */
    @Select("SELECT DISTINCT m.* FROM sys_menu m "
            + "JOIN sys_role_menu rm ON m.id = rm.menu_id "
            + "JOIN sys_user_role ur ON rm.role_id = ur.role_id "
            + "WHERE ur.user_id = #{userId} AND m.menu_scope = 2 "
            + "AND m.menu_type IN (1, 2) "
            + "AND m.visible = 1 AND m.status = 2 AND m.deleted = 0 "
            + "ORDER BY m.parent_id ASC, m.sort ASC")
    List<Menu> selectByUserId(@Param("userId") Long userId);

    /**
     * 按用户 ID 经角色查询其按钮级权限点（menu_type=3 的 perms）。
     *
     * <p>供 {@code UserRpcService.getPermissionCodes} 使用，替代原「角色→权限常量映射」。
     *
     * @param userId 当前登录用户 ID
     * @return 权限点列表（至多一条记录对应一个 perms），无按钮权限时返回空列表
     */
    @Select("SELECT DISTINCT m.perms FROM sys_menu m "
            + "JOIN sys_role_menu rm ON m.id = rm.menu_id "
            + "JOIN sys_user_role ur ON rm.role_id = ur.role_id "
            + "WHERE ur.user_id = #{userId} AND m.menu_type = 3 "
            + "AND m.deleted = 0 AND m.status = 2 "
            + "AND m.perms IS NOT NULL AND m.perms <> ''")
    List<String> selectPermsByUserId(@Param("userId") Long userId);
}