package com.xytang.system.rpc;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xytang.common.core.constant.CommonConstants;
import com.xytang.common.core.constant.DubboConstant;
import com.xytang.common.dubbo.UserRpcService;
import com.xytang.system.entity.Role;
import com.xytang.system.mapper.MenuMapper;
import com.xytang.system.mapper.RoleMapper;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

/**
 * 用户权限 RPC 提供者：对 StpInterface 等暴露用户角色码与权限点查询。
 *
 * <p>单角色 + 等级继承：角色码经 system_user.role_id → system_role 得出，并按
 * permission_level 返回自身及所有低等级角色码（高等级自动包含低等级）；权限点走
 * 「角色等级继承 → 角色关联菜单按钮 perms」（role_menu → system_menu menu_type=3），
 * 超级管理员（角色含 super_admin）返回全权限通配符。
 */
@DubboService(version = DubboConstant.V1)
@RequiredArgsConstructor
public class UserRpcServiceImpl implements UserRpcService {

    private final RoleMapper roleMapper;
    private final MenuMapper menuMapper;

    /**
     * 查询用户角色码列表（等级继承）。
     *
     * @param userId 用户 ID
     * @return 角色码列表（super_admin 返回 [super_admin, admin, user]；admin 返回 [admin, user]；user 返回 [user]）
     */
    @Override
    public List<String> getRoleCodes(Long userId) {
        return roleMapper.selectRoleCodesByUserId(userId);
    }

    /**
     * 查询用户权限点列表。
     *
     * @param userId 用户 ID
     * @return 权限点列表（角色含 super_admin 返回全权限通配符，其余按等级继承的按钮 perms 合并）
     */
    @Override
    public List<String> getPermissionCodes(Long userId) {
        List<String> roleCodes = roleMapper.selectRoleCodesByUserId(userId);
        if (roleCodes.contains(CommonConstants.SUPER_ADMIN_ROLE_CODE)) {
            return List.of(CommonConstants.SUPER_ADMIN_PERMS);
        }
        return menuMapper.selectPermsByUserId(userId);
    }

    @Override
    public Long getDefaultUserRoleId() {
        Role role = roleMapper.selectOne(new LambdaQueryWrapper<Role>()
                .eq(Role::getRoleCode, "user")
                .eq(Role::getDeleted, 0)
                .last("LIMIT 1"));
        return role != null ? role.getId() : null;
    }
}