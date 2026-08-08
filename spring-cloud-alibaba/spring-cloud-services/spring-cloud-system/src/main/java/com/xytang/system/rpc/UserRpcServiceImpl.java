package com.xytang.system.rpc;

import com.xytang.common.core.constant.CommonConstants;
import com.xytang.common.dubbo.UserRpcService;
import com.xytang.system.mapper.MenuMapper;
import com.xytang.system.mapper.RoleMapper;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.List;

/**
 * 用户权限 RPC 提供者：对 StpInterface 等暴露用户角色码与权限点查询。
 *
 * <p>角色码走 DB（sys_user_role JOIN sys_role）；权限点走「角色关联菜单的按钮 perms」
 * （sys_user_role → sys_role_menu → sys_menu menu_type=3），超级管理员
 * （角色含 super_admin）返回全权限通配符。
 */
@DubboService
@RequiredArgsConstructor
public class UserRpcServiceImpl implements UserRpcService {

    private final RoleMapper roleMapper;
    private final MenuMapper menuMapper;

    /**
     * 查询用户角色码列表。
     *
     * @param userId 用户 ID
     * @return 角色码列表（全部从 DB 查询，超管 root 关联 super_admin 角色故一并返回）
     */
    @Override
    public List<String> getRoleCodes(Long userId) {
        return roleMapper.selectRoleCodesByUserId(userId);
    }

    /**
     * 查询用户权限点列表。
     *
     * @param userId 用户 ID
     * @return 权限点列表（角色含 super_admin 返回全权限通配符，普通用户按其角色关联的按钮 perms 合并）
     */
    @Override
    public List<String> getPermissionCodes(Long userId) {
        List<String> roleCodes = roleMapper.selectRoleCodesByUserId(userId);
        // 超级管理员（角色含 super_admin）返回全权限通配符，不依赖具体菜单 perms
        if (roleCodes.contains(CommonConstants.SUPER_ADMIN_ROLE_CODE)) {
            return List.of(CommonConstants.SUPER_ADMIN_PERMS);
        }
        return menuMapper.selectPermsByUserId(userId);
    }
}