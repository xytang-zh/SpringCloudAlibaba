package com.xytang.system.rpc;

import com.xytang.common.core.constant.CommonConstants;
import com.xytang.common.dubbo.UserRpcService;
import com.xytang.system.mapper.RoleMapper;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 用户权限 RPC 提供者：对 StpInterface 等暴露用户角色码与权限点查询。
 *
 * <p>角色码走 DB（sys_user_role JOIN sys_role）；权限点暂用「角色→权限常量映射」，
 * 后续若补 sys_permission / sys_role_menu 权限表，仅需替换本类实现，RPC 契约不变。
 */
@DubboService
@RequiredArgsConstructor
public class UserRpcServiceImpl implements UserRpcService {

    /**
     * 角色 → 权限点常量映射（后续补权限表后替换为 DB 查询，见 {@link #ROLE_PERMS_DESC}）。
     */
    private static final Map<String, Set<String>> ROLE_PERMS = Map.of(
            "USER", Set.of("blog:article:read", "blog:comment:create"),
            "AUTHOR", Set.of("blog:article:read", "blog:comment:create",
                    "blog:article:create", "blog:article:update:own", "blog:article:delete:own"),
            "ADMIN", Set.of("blog:article:read", "blog:comment:create",
                    "blog:article:create", "blog:article:update:own", "blog:article:delete:own",
                    "blog:article:audit", "blog:comment:audit", "system:user:manage")
    );

    /** 权限映射说明：当前无 sys_permission/sys_role_menu 数据，临时用常量映射，后续补表后改为 DB 查询。 */
    private static final String ROLE_PERMS_DESC = "role-perms-constant-mapping";

    private final RoleMapper roleMapper;

    /**
     * 查询用户角色码列表。
     *
     * @param userId 用户 ID
     * @return 角色码列表（超管返回 super_admin，普通用户从 DB 查询）
     */
    @Override
    public List<String> getRoleCodes(Long userId) {
        // 超管双保险：StpInterface 已对 loginId=0 短路，此处防御直接 RPC 调用
        if (CommonConstants.SUPER_ADMIN_ID.equals(userId)) {
            return List.of(CommonConstants.SUPER_ADMIN_ROLE_CODE);
        }
        return roleMapper.selectRoleCodesByUserId(userId);
    }

    /**
     * 查询用户权限点列表。
     *
     * @param userId 用户 ID
     * @return 权限点列表（超管返回全权限通配符，普通用户按角色→常量映射合并）
     */
    @Override
    public List<String> getPermissionCodes(Long userId) {
        if (CommonConstants.SUPER_ADMIN_ID.equals(userId)) {
            return List.of(CommonConstants.SUPER_ADMIN_PERMS);
        }
        List<String> roleCodes = roleMapper.selectRoleCodesByUserId(userId);
        // 按角色从常量映射取权限点，去重合并
        Set<String> perms = new LinkedHashSet<>();
        for (String roleCode : roleCodes) {
            Set<String> rolePerms = ROLE_PERMS.get(roleCode);
            if (rolePerms != null) {
                perms.addAll(rolePerms);
            }
        }
        return new ArrayList<>(perms);
    }
}