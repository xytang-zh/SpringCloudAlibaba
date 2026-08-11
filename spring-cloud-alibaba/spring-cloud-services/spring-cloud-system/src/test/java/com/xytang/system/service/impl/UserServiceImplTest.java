package com.xytang.system.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.xytang.common.core.constant.CommonConstants;
import com.xytang.system.entity.User;
import com.xytang.system.enums.UserStatus;
import com.xytang.system.mapper.RoleMapper;
import com.xytang.system.mapper.UserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户服务实现测试：覆盖启动兜底 {@code resetSuperAdmin} 的保存/更新/逻辑删除恢复分支，
 * 以及 Redis 登录风控 Key 清理与密码加密。
 *
 * <p>MyBatis-Plus 3.5.9 的 {@code saveOrUpdate} 委托给 {@code baseMapper.insertOrUpdate}
 * （内部按主键是否为空判断 insert/update），故测试统一验证 {@code insertOrUpdate} 被调用
 * 并捕获实体参数断言字段收敛。</p>
 */
@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    private static final String ROOT_USERNAME = "root";
    private static final String ROOT_PASSWORD = "Abcd1234";
    private static final String ENCODED_PASSWORD = "$argon2id$v=19$m=16384,t=3,p=2$encoded";
    private static final Long ROOT_ID = 9001L;
    private static final String LOGIN_LOCK_KEY = "auth:login:lock:" + ROOT_USERNAME;
    private static final String LOGIN_FAIL_KEY = "auth:login:fail:" + ROOT_USERNAME;

    @Mock
    private UserMapper userMapper;

    @Mock
    private RoleMapper roleMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @InjectMocks
    private UserServiceImpl userService;

    @BeforeAll
    static void initTableInfo() {
        // resetSuperAdmin 内部调用 saveOrUpdate，依赖 MyBatis-Plus 的 TableInfo 元数据；
        // 纯单元测试无 Spring 上下文，需手动初始化 User 实体的表信息
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, User.class);
    }

    @BeforeEach
    void setUp() {
        // baseMapper 是 ServiceImpl 父类的 protected 字段，@InjectMocks 不会注入，
        // 需通过反射手动指向 mock 的 UserMapper，使 saveOrUpdate 内部走 mock 分支
        ReflectionTestUtils.setField(userService, "baseMapper", userMapper);
    }

    @Test
    void resetSuperAdminWhenRootExistsShouldUpdateAndClearRedisKeys() {
        User existing = new User();
        existing.setId(ROOT_ID);
        existing.setUsername(ROOT_USERNAME);
        existing.setStatus(UserStatus.DISABLE);
        existing.setRoleId(2L);
        existing.setDeleted(CommonConstants.DEL_FLAG_NOT_DELETED);
        when(userMapper.selectLatestByUsername(ROOT_USERNAME)).thenReturn(existing);
        when(passwordEncoder.encode(ROOT_PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(userMapper.insertOrUpdate(any(User.class))).thenReturn(true);

        userService.resetSuperAdmin();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insertOrUpdate(captor.capture());
        verify(stringRedisTemplate).delete(LOGIN_LOCK_KEY);
        verify(stringRedisTemplate).delete(LOGIN_FAIL_KEY);
        verify(passwordEncoder).encode(ROOT_PASSWORD);

        User saved = captor.getValue();
        assertEquals(ROOT_ID, saved.getId());
        assertEquals(ROOT_USERNAME, saved.getUsername());
        assertEquals(ENCODED_PASSWORD, saved.getPassword());
        assertEquals(UserStatus.NORMAL, saved.getStatus());
        assertEquals(CommonConstants.SUPER_ADMIN_ROLE_ID, saved.getRoleId());
        assertEquals(CommonConstants.DEL_FLAG_NOT_DELETED, saved.getDeleted());
        assertEquals(0, saved.getFailCount());
        assertNull(saved.getLockUntil());
    }

    @Test
    void resetSuperAdminWhenRootNotExistsShouldInsert() {
        when(userMapper.selectLatestByUsername(ROOT_USERNAME)).thenReturn(null);
        when(passwordEncoder.encode(ROOT_PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(userMapper.insertOrUpdate(any(User.class))).thenReturn(true);

        userService.resetSuperAdmin();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insertOrUpdate(captor.capture());
        verify(stringRedisTemplate).delete(LOGIN_LOCK_KEY);
        verify(stringRedisTemplate).delete(LOGIN_FAIL_KEY);

        User saved = captor.getValue();
        assertNull(saved.getId());
        assertEquals(ROOT_USERNAME, saved.getUsername());
        assertEquals("超级管理员", saved.getNickname());
        assertEquals("root@example.com", saved.getEmail());
        assertEquals(ENCODED_PASSWORD, saved.getPassword());
        assertEquals(UserStatus.NORMAL, saved.getStatus());
        assertEquals(CommonConstants.SUPER_ADMIN_ROLE_ID, saved.getRoleId());
        assertEquals(CommonConstants.DEL_FLAG_NOT_DELETED, saved.getDeleted());
    }

    @Test
    void resetSuperAdminWhenRootLogicDeletedShouldRestoreThenUpdate() {
        User logicDeleted = new User();
        logicDeleted.setId(ROOT_ID);
        logicDeleted.setUsername(ROOT_USERNAME);
        logicDeleted.setDeleted(CommonConstants.DEL_FLAG_DELETED);
        when(userMapper.selectLatestByUsername(ROOT_USERNAME)).thenReturn(logicDeleted);
        when(userMapper.restoreDeletedByUsername(ROOT_USERNAME)).thenReturn(1);
        when(passwordEncoder.encode(ROOT_PASSWORD)).thenReturn(ENCODED_PASSWORD);
        when(userMapper.insertOrUpdate(any(User.class))).thenReturn(true);

        userService.resetSuperAdmin();

        verify(userMapper).restoreDeletedByUsername(ROOT_USERNAME);
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).insertOrUpdate(captor.capture());
        assertEquals(CommonConstants.DEL_FLAG_NOT_DELETED, captor.getValue().getDeleted());
        assertEquals(UserStatus.NORMAL, captor.getValue().getStatus());
    }
}