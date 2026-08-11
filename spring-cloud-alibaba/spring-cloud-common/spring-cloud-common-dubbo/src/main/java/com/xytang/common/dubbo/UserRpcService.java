package com.xytang.common.dubbo;

import java.util.List;

/**
 * 用户权限 RPC 契约：供 StpInterface 等通过 Dubbo 调用 system 服务查询用户角色码与权限点。
 *
 * <p>契约仅定义方法与返回类型，不引入 Dubbo 运行时依赖；system 服务负责实现并暴露，
 * 各业务服务与认证中心负责消费。
 */
public interface UserRpcService {

    /**
     * 查询用户角色码列表（如 super_admin / ADMIN / AUTHOR / USER）。
     *
     * @param userId 用户 ID（雪花 ID）
     * @return 角色码列表，无角色时返回空列表
     */
    List<String> getRoleCodes(Long userId);

    /**
     * 查询用户权限点列表（如 blog:article:audit、system:user:create）。
     *
     * @param userId 用户 ID（雪花 ID）
     * @return 权限点列表，无权限时返回空列表
     */
    List<String> getPermissionCodes(Long userId);

    /**
     * 查询默认注册角色（「user」）的 ID。
     *
     * <p>默认方法空实现，避免未升级 Consumer 编译失败；System Provider 侧 override 真实逻辑。
     *
     * @return 默认角色 ID；未配置时返回 {@code null}
     */
    @SuppressWarnings("unused")
    default Long getDefaultUserRoleId() {
        return null;
    }
}