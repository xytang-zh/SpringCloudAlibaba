package com.xytang.system.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xytang.common.core.constant.CommonConstants;
import com.xytang.common.core.exception.BusinessException;
import com.xytang.common.core.exception.LastSuperAdminException;
import com.xytang.common.core.exception.UserNotFoundException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.core.response.PageResult;
import com.xytang.system.dto.UserCreateDTO;
import com.xytang.system.dto.UserPageQuery;
import com.xytang.system.dto.UserUpdateDTO;
import com.xytang.system.entity.User;
import com.xytang.system.enums.UserStatus;
import com.xytang.system.mapper.RoleMapper;
import com.xytang.system.mapper.UserMapper;
import com.xytang.system.service.UserService;
import com.xytang.system.vo.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 用户服务实现：用户 CRUD、密码重置、状态变更与按用户名查询。
 *
 * <p>安全约束：密码一律通过 {@code PasswordEncoder}（Argon2id）加密后落库；
 * 手机号/邮箱在出参前脱敏，避免敏感信息泄露；禁删最后一个超管。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private static final int PHONE_MIN_LEN = 7;
    private static final int PHONE_HEAD_LEN = 3;
    private static final int PHONE_TAIL_LEN = 4;

    /** auth 登录失败计数 Redis Key 前缀（对齐 spring-cloud-auth AuthConstants.LOGIN_FAIL_PREFIX） */
    private static final String LOGIN_FAIL_PREFIX = "auth:login:fail:";
    /** auth 登录锁定标记 Redis Key 前缀（对齐 spring-cloud-auth AuthConstants.LOGIN_LOCK_PREFIX） */
    private static final String LOGIN_LOCK_PREFIX = "auth:login:lock:";

    private final PasswordEncoder passwordEncoder;

    private final RoleMapper roleMapper;

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 分页查询用户，支持关键字（用户名/昵称模糊）、状态、角色过滤，按创建时间倒序。
     *
     * @param query 分页与过滤条件
     * @return 用户分页结果（手机号/邮箱已脱敏）
     */
    @Override
    public PageResult<UserVO> page(UserPageQuery query) {
        Page<User> page = new Page<>(query.getPage(), query.getSize());
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getUsername())) {
            wrapper.like(User::getUsername, query.getUsername());
        }
        if (StringUtils.hasText(query.getNickname())) {
            wrapper.like(User::getNickname, query.getNickname());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            // keyword 兼容旧调用：匹配账号或昵称，用嵌套分组保证与 username/nickname/status 保持 AND
            wrapper.and(w -> w.like(User::getUsername, query.getKeyword())
                    .or().like(User::getNickname, query.getKeyword()));
        }
        if (query.getStatus() != null) {
            wrapper.eq(User::getStatus, query.getStatus());
        }
        if (query.getRoleId() != null) {
            wrapper.eq(User::getRoleId, query.getRoleId());
        }
        wrapper.orderByDesc(User::getCreateTime);
        Page<User> result = baseMapper.selectPage(page, wrapper);
        List<UserVO> list = result.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(list, result.getTotal(), (int) result.getCurrent(), (int) result.getSize());
    }

    /**
     * 查询用户详情并转 VO（手机号/邮箱脱敏）。
     *
     * @param id 用户 ID
     * @return 用户详情 VO
     * @throws UserNotFoundException 用户不存在时抛出
     */
    @Override
    public UserVO getDetail(Long id) {
        User user = baseMapper.selectById(id);
        if (user == null) {
            throw new UserNotFoundException();
        }
        return toVO(user);
    }

    /**
     * 新增用户：先查重再插入，密码经 Argon2id 加密，默认正常状态。
     *
     * @param dto 新增用户入参
     * @return 新用户 ID
     * @throws BusinessException 用户名已存在时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(UserCreateDTO dto) {
        // 1. 用户名查重（唯一索引兜底并发）
        if (loadUserByUsername(dto.getUsername()) != null) {
            throw new BusinessException(BizCode.SYS_USER_EXISTED);
        }
        // 2. 组装用户：密码 Argon2id 加密、默认正常状态、失败计数清零、单角色（未指定默认 user 角色）
        User user = new User();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setNickname(dto.getNickname());
        user.setEmail(dto.getEmail());
        user.setPhone(dto.getPhone());
        user.setRoleId(dto.getRoleId() != null ? dto.getRoleId() : CommonConstants.USER_ROLE_ID);
        user.setStatus(UserStatus.NORMAL);
        user.setFailCount(0);
        baseMapper.insert(user);
        log.info("[User] create: id={} username={}", user.getId(), user.getUsername());
        return user.getId();
    }

    /**
     * 更新用户：仅更新传入的非空字段；状态改为禁用时需先校验非最后一个超管。
     *
     * @param dto 用户更新入参（含 id 与待更新字段）
     * @throws UserNotFoundException       用户不存在时抛出
     * @throws LastSuperAdminException     禁用最后一个超管时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(UserUpdateDTO dto) {
        User user = baseMapper.selectById(dto.getId());
        if (user == null) {
            throw new UserNotFoundException();
        }
        if (dto.getNickname() != null) {
            user.setNickname(dto.getNickname());
        }
        if (dto.getEmail() != null) {
            user.setEmail(dto.getEmail());
        }
        if (dto.getPhone() != null) {
            user.setPhone(dto.getPhone());
        }
        if (dto.getBio() != null) {
            user.setBio(dto.getBio());
        }
        if (dto.getAvatar() != null) {
            user.setAvatar(dto.getAvatar());
        }
        if (dto.getRoleId() != null) {
            user.setRoleId(dto.getRoleId());
        }
        if (dto.getStatus() != null) {
            if (UserStatus.DELETED == dto.getStatus()) {
                guardLastSuperAdmin(user.getId());
            }
            user.setStatus(dto.getStatus());
        }
        if (dto.getVersion() != null) {
            user.setVersion(dto.getVersion());
        }
        baseMapper.updateById(user);
    }

    /**
     * 软删除用户：置 status 为已删除，不物理删除；禁止删除最后一个超管。
     *
     * @param id 用户 ID
     * @throws LastSuperAdminException 删除最后一个超管时抛出
     * @throws UserNotFoundException   用户不存在时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        guardLastSuperAdmin(id);
        User user = baseMapper.selectById(id);
        if (user == null) {
            throw new UserNotFoundException();
        }
        user.setStatus(UserStatus.DELETED);
        baseMapper.updateById(user);
    }

    /**
     * 重置用户密码：新密码 Argon2id 加密，同时清零登录失败计数与锁定到期时间。
     *
     * @param id     用户 ID
     * @param newPwd 新明文密码
     * @throws UserNotFoundException 用户不存在时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long id, String newPwd) {
        User user = baseMapper.selectById(id);
        if (user == null) {
            throw new UserNotFoundException();
        }
        user.setPassword(passwordEncoder.encode(newPwd));
        user.setFailCount(0);
        user.setLockUntil(null);
        baseMapper.updateById(user);
    }

    /**
     * 启用/禁用用户：禁用（软删除语义）前校验非最后一个超管。
     *
     * @param id     用户 ID
     * @param status 目标状态（UserStatus 枚举，传 DELETED 视为删除）
     * @throws LastSuperAdminException 禁用最后一个超管时抛出
     * @throws UserNotFoundException   用户不存在时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, UserStatus status) {
        if (UserStatus.DELETED == status) {
            guardLastSuperAdmin(id);
        }
        User user = baseMapper.selectById(id);
        if (user == null) {
            throw new UserNotFoundException();
        }
        user.setStatus(status);
        baseMapper.updateById(user);
    }

    /**
     * 解锁用户：清零失败计数与锁定截止时间，并清除 auth 登录风控的 Redis 锁定标记。
     *
     * @param id 用户 ID
     * @throws UserNotFoundException 用户不存在时抛出
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unlock(Long id) {
        User user = baseMapper.selectById(id);
        if (user == null) {
            throw new UserNotFoundException();
        }
        user.setFailCount(0);
        user.setLockUntil(null);
        baseMapper.updateById(user);
        // 同步清除 auth 登录风控的 Redis 锁定标记与失败计数（key 与 spring-cloud-auth 对齐）
        stringRedisTemplate.delete(LOGIN_LOCK_PREFIX + user.getUsername());
        stringRedisTemplate.delete(LOGIN_FAIL_PREFIX + user.getUsername());
    }

    /**
     * 按用户名精确查询用户（登录/认证场景复用，LIMIT 1 兜底同名异常数据）。
     *
     * @param username 登录账号
     * @return 用户实体；不存在返回 null
     */
    @Override
    public User loadUserByUsername(String username) {
        return baseMapper.selectOne(new LambdaQueryWrapper<User>()
            .eq(User::getUsername, username)
            .last("LIMIT 1"));
    }

    /**
     * 踢用户下线：先校验用户存在，再调用 Sa-Token 的 {@code kickout} 注销其全部登录态。
     *
     * <p>Sa-Token 会话存于共享 Redis，本方法调用后该用户所有会话立即失效；
     * 管理器权限校验由 Controller 的 {@code @SaCheckPermission} 承担。</p>
     *
     * @param id 用户 ID
     * @throws UserNotFoundException 用户不存在时抛出
     */
    @Override
    public void kickout(Long id) {
        User user = baseMapper.selectById(id);
        if (user == null) {
            throw new UserNotFoundException();
        }
        StpUtil.kickout(id);
        log.info("[User] kickout: targetUserId={} operator={}", id, StpUtil.getLoginIdAsLong());
    }

    /**
     * 启动时兜底收敛超级管理员（root）账号：保存或更新 root 记录，密码重置为 Abcd1234（Argon2id 加密）、
     * 状态置为正常、角色置为 super_admin，清除 Redis 登录风控标记，并在控制台输出账号与明文密码。
     *
     * <p>由 {@code ApplicationRunner} 在服务启动完成后调用，保证学习环境每次启动后
     * {@code root / Abcd1234} 凭据确定可登录。重复执行安全（幂等）。</p>
     */
    @Override
    public void resetSuperAdmin() {
        final String rootUsername = "root";
        final String plainPassword = "Abcd1234";

        // 用"含逻辑删除"查询兜底：root 正常受 guardLastSuperAdmin 保护不会被逻辑删除，
        // 但数据库可能被手工改坏（学习场景），需恢复 deleted=0，避免唯一索引冲突或无法登录
        User user = baseMapper.selectLatestByUsername(rootUsername);
        if (user == null) {
            user = new User();
            user.setUsername(rootUsername);
            user.setNickname("超级管理员");
            user.setEmail("root@example.com");
        }
        if (user.getDeleted() != null && user.getDeleted() == CommonConstants.DEL_FLAG_DELETED) {
            // @TableLogic 会对 update 追加 deleted=0 条件，先物理恢复再更新，否则更新已删除记录会命中 0 行
            baseMapper.restoreDeletedByUsername(rootUsername);
        }
        user.setPassword(passwordEncoder.encode(plainPassword));
        user.setStatus(UserStatus.NORMAL);
        user.setRoleId(CommonConstants.SUPER_ADMIN_ROLE_ID);
        user.setFailCount(0);
        user.setLockUntil(null);
        user.setDeleted(CommonConstants.DEL_FLAG_NOT_DELETED);
        saveOrUpdate(user);

        // 同步清除 auth 登录风控的 Redis 锁定标记与失败计数（key 与 spring-cloud-auth 对齐）
        stringRedisTemplate.delete(LOGIN_LOCK_PREFIX + rootUsername);
        stringRedisTemplate.delete(LOGIN_FAIL_PREFIX + rootUsername);

        // 学习向授权例外：项目所有者明确要求启动时输出 root 账号与明文密码，
        // 供学习者直接从控制台取用；违反默认"日志禁打密码"红线，仅限本启动初始化方法。
        log.info("[SuperAdmin] 已重置超级管理员凭据 -> 账号: {} | 明文密码: {}", rootUsername, plainPassword);
    }

    // 保护超级管理员：禁止禁用/删除 super_admin 角色用户（role_id=1），避免失去唯一超管
    private void guardLastSuperAdmin(Long userId) {
        if (userId == null) {
            return;
        }
        User user = baseMapper.selectById(userId);
        if (user != null && CommonConstants.SUPER_ADMIN_ROLE_ID.equals(user.getRoleId())) {
            throw new LastSuperAdminException();
        }
    }

    // 实体转 VO：手机号/邮箱脱敏，角色码经 roleMapper 解析
    private UserVO toVO(User user) {
        String roleCode = null;
        if (user.getRoleId() != null) {
            com.xytang.system.entity.Role role = roleMapper.selectById(user.getRoleId());
            roleCode = role != null ? role.getRoleCode() : null;
        }
        return UserVO.builder()
            .id(user.getId())
            .username(user.getUsername())
            .nickname(user.getNickname())
            .email(maskEmail(user.getEmail()))
            .phone(maskPhone(user.getPhone()))
            .avatar(user.getAvatar())
            .bio(user.getBio())
            .roleId(user.getRoleId())
            .roleCode(roleCode)
            .status(user.getStatus().getCode())
            .statusText(user.getStatus().getDesc())
            .lastLoginTime(user.getLastLoginTime())
            .lastLoginIp(user.getLastLoginIp())
            .failCount(user.getFailCount())
            .lockUntil(user.getLockUntil())
            .createTime(user.getCreateTime())
            .roles(roleCode == null ? Collections.emptyList() : List.of(roleCode))
            .build();
    }

    // 邮箱脱敏：保留首字符与域名，中间打码（如 a***@x.com）
    private String maskEmail(String email) {
        if (email == null || email.isBlank() || !email.contains("@")) {
            return email;
        }
        int at = email.indexOf('@');
        String prefix = email.substring(0, at);
        String maskedPrefix = prefix.isEmpty() ? ""
                : prefix.charAt(0) + "*".repeat(Math.max(0, prefix.length() - 1));
        return maskedPrefix + email.substring(at);
    }

    // 手机号脱敏：保留前 3 位与后 4 位，中间打码（如 138****1234）
    private String maskPhone(String phone) {
        if (phone == null || phone.length() < PHONE_MIN_LEN) {
            return phone;
        }
        return phone.substring(0, PHONE_HEAD_LEN) + "****"
            + phone.substring(phone.length() - PHONE_TAIL_LEN);
    }

}
