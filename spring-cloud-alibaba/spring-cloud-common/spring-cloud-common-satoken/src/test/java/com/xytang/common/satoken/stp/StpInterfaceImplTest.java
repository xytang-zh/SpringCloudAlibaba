package com.xytang.common.satoken.stp;

import com.xytang.common.core.constant.CommonConstants;
import com.xytang.common.dubbo.UserRpcService;
import com.xytang.common.redis.util.RedisOperator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * StpInterfaceImpl 角色/权限查询测试。
 *
 * <p>超级管理员（数据库角色含 super_admin，如 root）权限查询应返回全权限通配符；
 * 非超管走「Redis 缓存未命中 → Dubbo 回源」链路，
 * 本测试用 Mockito 模拟 StringRedisTemplate（缓存未命中）与 UserRpcService（返回空列表）。
 */
class StpInterfaceImplTest {

    private static final Long NORMAL_ID = 100L;
    private static final Long SUPER_ID = 9001L;

    private final StringRedisTemplate stringRedisTemplate = mock(StringRedisTemplate.class);
    private final RedisOperator redisOperator = new RedisOperator(stringRedisTemplate);
    private final UserRpcService userRpcService = mock(UserRpcService.class);
    private final StpInterfaceImpl stpInterface = new StpInterfaceImpl(redisOperator);

    @BeforeEach
    void setUp() {
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
        // 缓存未命中：get 返回 null
        when(valueOps.get(ArgumentMatchers.anyString())).thenReturn(null);
        // Dubbo 回源返回空列表（模拟无角色/权限用户）
        when(userRpcService.getRoleCodes(NORMAL_ID)).thenReturn(List.of());
        when(userRpcService.getPermissionCodes(NORMAL_ID)).thenReturn(List.of());
        // 超管 root：角色含 super_admin
        when(userRpcService.getRoleCodes(SUPER_ID)).thenReturn(List.of(CommonConstants.SUPER_ADMIN_ROLE_CODE));
        // @DubboReference 私有字段通过反射注入 mock，避免真实 Dubbo 调用
        ReflectionTestUtils.setField(stpInterface, "userRpcService", userRpcService);
    }

    @Test
    void superAdminRoleShouldGetWildcardPermission() {
        List<String> perms = stpInterface.getPermissionList(SUPER_ID, "login");
        assertEquals(List.of(CommonConstants.SUPER_ADMIN_PERMS), perms);
    }

    @Test
    void superAdminRoleShouldGetSuperAdminRole() {
        List<String> roles = stpInterface.getRoleList(SUPER_ID, "login");
        assertEquals(List.of(CommonConstants.SUPER_ADMIN_ROLE_CODE), roles);
    }

    @Test
    void normalUserShouldGetEmptyPermissionAndRole() {
        assertEquals(List.of(), stpInterface.getPermissionList(NORMAL_ID, "login"));
        assertEquals(List.of(), stpInterface.getRoleList(NORMAL_ID, "login"));
    }

    @Test
    void nullLoginIdShouldGetEmptyPermissionAndRole() {
        assertEquals(List.of(), stpInterface.getPermissionList(null, "login"));
        assertEquals(List.of(), stpInterface.getRoleList(null, "login"));
    }
}