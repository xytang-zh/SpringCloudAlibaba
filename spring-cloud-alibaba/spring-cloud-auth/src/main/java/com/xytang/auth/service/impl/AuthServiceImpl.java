package com.xytang.auth.service.impl;

import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xytang.auth.constant.AuthConstants;
import com.xytang.auth.dto.LoginDTO;
import com.xytang.auth.dto.PasswordUpdateDTO;
import com.xytang.auth.dto.RefreshTokenDTO;
import com.xytang.auth.dto.RegisterDTO;
import com.xytang.auth.entity.AuthUser;
import com.xytang.auth.enums.DeviceTypeEnum;
import com.xytang.auth.enums.LoginTypeEnum;
import com.xytang.auth.enums.UserStatus;
import com.xytang.auth.mapper.AuthUserMapper;
import com.xytang.auth.service.AuthService;
import com.xytang.auth.service.CaptchaService;
import com.xytang.auth.service.LoginRiskService;
import com.xytang.auth.vo.LoginVO;
import com.xytang.auth.vo.UserInfoVO;
import com.xytang.common.core.constant.CommonConstants;
import com.xytang.common.core.constant.DubboConstant;
import com.xytang.common.core.exception.AuthException;
import com.xytang.common.core.exception.UserNotFoundException;
import com.xytang.common.core.response.BizCode;
import com.xytang.common.dubbo.UserRpcService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.rpc.RpcException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.NonTransientDataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import cn.hutool.core.util.RandomUtil;

/**
 * 认证服务实现：登录/注销/当前用户/修改密码/踢人下线/Refresh Token 刷新。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private static final int PHONE_MIN_LEN = 7;
    private static final int PHONE_HEAD_LEN = 3;
    private static final int PHONE_TAIL_LEN = 4;
    private static final int REFRESH_TOKEN_LENGTH = 64;
    private static final long DEFAULT_ROLE_CACHE_TTL_MS = 3600_000L;

    @DubboReference(
            version = DubboConstant.V1,
            check = false,
            timeout = DubboConstant.DEFAULT_TIMEOUT,
            retries = DubboConstant.DEFAULT_RETRIES_WRITE
    )
    @SuppressWarnings("SpringJavaAutowiredFieldsWarningInspection")
    private UserRpcService userRpcService;

    private volatile Long cachedDefaultRoleId;
    private volatile long defaultRoleIdCacheUntil;

    private final AuthUserMapper authUserMapper;
    private final CaptchaService captchaService;
    private final LoginRiskService loginRiskService;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public LoginVO login(LoginDTO dto, String ip, String userAgent) {
        if (!captchaService.verify(dto.getCaptchaKey(), dto.getCaptchaCode())) {
            log.warn("文字验证码无效或已过期，captchaKey={}", dto.getCaptchaKey());
            throw new AuthException(BizCode.AUTH_CAPTCHA_ERROR);
        }

        loginRiskService.assertNotLocked(dto.getAccount());

        AuthUser user = authUserMapper.selectOne(new LambdaQueryWrapper<AuthUser>()
                .eq(AuthUser::getUsername, dto.getAccount())
                .last("LIMIT 1"));
        if (user == null) {
            loginRiskService.recordFailure(dto.getAccount());
            log.warn("用户不存在，account={}", dto.getAccount());
            throw new AuthException(BizCode.AUTH_PASSWORD_ERROR, "账号或密码错误");
        }

        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            loginRiskService.recordFailure(dto.getAccount());
            log.warn("Argon2id 密码校验不匹配，username={}", dto.getAccount());
            throw new AuthException(BizCode.AUTH_PASSWORD_ERROR, "账号或密码错误");
        }

        if (user.getStatus() == null
                || UserStatus.NORMAL != user.getStatus()) {
            log.warn("用户已被禁用，username={}, status={}", dto.getAccount(), user.getStatus());
            throw new AuthException(BizCode.AUTH_USER_DISABLED);
        }

        loginRiskService.clearFailure(dto.getAccount());
        long timeout = Boolean.TRUE.equals(dto.getRememberMe())
                ? AuthConstants.REMEMBER_ME_TIMEOUT_SECONDS
                : AuthConstants.LOGIN_TOKEN_TIMEOUT_SECONDS;
        List<String> roleCodes = getRoleCodesSafe(user.getId());
        return doLogin(user, timeout, LoginTypeEnum.LOGIN, ip, userAgent, roleCodes, List.of());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LoginVO register(RegisterDTO dto, String ip, String userAgent) {
        if (!dto.getPassword().equals(dto.getConfirmPassword())) {
            throw new AuthException(BizCode.PARAM_ERROR, "两次输入的密码不一致");
        }

        AuthUser exists = authUserMapper.selectOne(new LambdaQueryWrapper<AuthUser>()
                .eq(AuthUser::getUsername, dto.getAccount())
                .last("LIMIT 1"));
        if (exists != null) {
            throw new AuthException(BizCode.AUTH_USER_EXISTED, "账号已存在");
        }

        Long defaultRoleId = getDefaultUserRoleIdWithCache();
        AuthUser user = new AuthUser();
        user.setUsername(dto.getAccount());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setNickname(dto.getAccount());
        user.setRoleId(defaultRoleId != null ? defaultRoleId : CommonConstants.USER_ROLE_ID);
        user.setStatus(UserStatus.NORMAL);
        try {
            authUserMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new AuthException(BizCode.AUTH_USER_EXISTED, "账号已存在");
        }

        List<String> roleCodes = getRoleCodesSafe(user.getId());
        return doLogin(user, AuthConstants.LOGIN_TOKEN_TIMEOUT_SECONDS, LoginTypeEnum.LOGIN,
                ip, userAgent, roleCodes, List.of());
    }

    /**
     * 登录成功公共流程：签发会话、更新登录信息、发 Refresh Token、记日志事件。
     *
     * @param user      已通过校验的用户
     * @param timeout   Token 有效期（秒）
     * @param loginType 登录类型
     * @param ip        客户端 IP
     * @param userAgent 客户端 UA
     * @param roles     角色 code 列表
     * @param perms     权限点列表
     * @return 登录返回 VO
     */
    private LoginVO doLogin(AuthUser user, long timeout, LoginTypeEnum loginType,
                            String ip, String userAgent, List<String> roles, List<String> perms) {
        SaLoginParameter param = new SaLoginParameter()
                .setDeviceType(DeviceTypeEnum.PC.name())
                .setTimeout(timeout)
                .setIsLastingCookie(Boolean.TRUE);
        StpUtil.login(user.getId(), param);

        AuthUser update = new AuthUser();
        update.setId(user.getId());
        update.setLastLoginTime(LocalDateTime.now());
        update.setLastLoginIp(ip);
        authUserMapper.updateById(update);

        String refreshToken = RandomUtil.randomString(REFRESH_TOKEN_LENGTH);
        String refreshKey = AuthConstants.REFRESH_TOKEN_PREFIX + refreshToken;
        String userRefreshKey = AuthConstants.USER_REFRESH_TOKENS_PREFIX + user.getId();
        try {
            stringRedisTemplate.opsForValue().set(
                    refreshKey,
                    String.valueOf(user.getId()),
                    AuthConstants.REMEMBER_ME_TIMEOUT_SECONDS,
                    TimeUnit.SECONDS);
            stringRedisTemplate.opsForSet().add(userRefreshKey, refreshKey);
            stringRedisTemplate.expire(userRefreshKey,
                    AuthConstants.REMEMBER_ME_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (NonTransientDataAccessException re) {
            log.warn("[Auth] Refresh Token Redis 写入失败，降级继续（无 refresh，强制登录生命周期=accessToken），"
                    + "userId={}, cause={}", user.getId(), re.getMessage());
        }

        return LoginVO.builder()
                .tokenName(StpUtil.getTokenName())
                .tokenValue(StpUtil.getTokenValue())
                .expiresIn(timeout)
                .userId(user.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .avatar(user.getAvatar())
                .roles(roles)
                .perms(perms)
                .refreshToken(refreshToken)
                .build();
    }

    @Override
    public void logout() {
        if (!StpUtil.isLogin()) {
            return;
        }
        Long userId = StpUtil.getLoginIdAsLong();
        StpUtil.logout();
        cleanupAllRefreshTokensForUser(userId);
    }

    @Override
    public UserInfoVO currentUser() {
        Long userId = StpUtil.getLoginIdAsLong();
        AuthUser user = authUserMapper.selectById(userId);
        if (user == null) {
            log.warn("当前登录用户在 system_user 表不存在，userId={}", userId);
            throw new UserNotFoundException();
        }
        List<String> roleCodes = getRoleCodesSafe(userId);
        List<UserInfoVO.RoleBriefVO> roles = roleCodes.stream()
                .map(code -> UserInfoVO.RoleBriefVO.builder()
                        .code(code)
                        .name(code)
                        .build())
                .collect(Collectors.toList());
        List<String> perms = roleCodes.contains(CommonConstants.SUPER_ADMIN_ROLE_CODE)
                ? List.of(CommonConstants.SUPER_ADMIN_PERMS)
                : List.of();
        return UserInfoVO.builder()
            .id(user.getId())
            .username(user.getUsername())
            .nickname(user.getNickname())
            .email(maskEmail(user.getEmail()))
            .phone(maskPhone(user.getPhone()))
            .avatar(user.getAvatar())
            .roleId(user.getRoleId())
            .roles(roles)
            .perms(perms)
            .lastLoginTime(user.getLastLoginTime())
            .lastLoginIp(user.getLastLoginIp())
            .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePassword(PasswordUpdateDTO dto) {
        if (!dto.getNewPassword().equals(dto.getConfirmPassword())) {
            throw new AuthException(BizCode.PARAM_ERROR, "两次密码不一致");
        }
        Long userId = StpUtil.getLoginIdAsLong();
        AuthUser user = authUserMapper.selectById(userId);
        if (user == null) {
            throw new UserNotFoundException();
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            log.warn("原密码不匹配，userId={}", userId);
            throw new AuthException(BizCode.AUTH_PASSWORD_ERROR, "原密码错误");
        }
        if (passwordEncoder.matches(dto.getNewPassword(), user.getPassword())) {
            throw new AuthException(BizCode.PARAM_ERROR, "新密码不能与原密码相同");
        }
        AuthUser update = new AuthUser();
        update.setId(user.getId());
        update.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        authUserMapper.updateById(update);
        StpUtil.logout();
        cleanupAllRefreshTokensForUser(userId);
    }

    @Override
    public void kickout(Long userId) {
        Long currentUserId = StpUtil.getLoginIdAsLong();
        if (currentUserId.equals(userId)) {
            throw new AuthException(BizCode.PARAM_ERROR, "禁止踢自己下线");
        }
        StpUtil.kickout(userId);
        cleanupAllRefreshTokensForUser(userId);
        log.info("[Auth] kickout: targetUserId={} operator={}", userId, currentUserId);
    }

    @Override
    public LoginVO refreshToken(RefreshTokenDTO dto, String ip, String userAgent) {
        String incoming = dto.getRefreshToken();
        String refreshKey = AuthConstants.REFRESH_TOKEN_PREFIX + incoming;

        Object userIdRaw;
        try {
            userIdRaw = stringRedisTemplate.opsForValue().getAndDelete(refreshKey);
        } catch (NonTransientDataAccessException re) {
            log.warn("[Auth] refreshToken Redis getAndDelete 失败，降级强制重登录，cause={}", re.getMessage());
            throw new AuthException(BizCode.AUTH_REFRESH_TOKEN_INVALID);
        }

        if (userIdRaw == null || !StringUtils.hasText(userIdRaw.toString())) {
            log.warn("[Auth] refreshToken 不存在或已过期，拒绝刷新");
            throw new AuthException(BizCode.AUTH_REFRESH_TOKEN_INVALID);
        }
        Long userId;
        try {
            userId = Long.parseLong(userIdRaw.toString());
        } catch (NumberFormatException nfe) {
            log.warn("[Auth] refreshToken 存储值非法 userIdRaw={}", userIdRaw);
            throw new AuthException(BizCode.AUTH_REFRESH_TOKEN_INVALID);
        }

        String userRefreshKey = AuthConstants.USER_REFRESH_TOKENS_PREFIX + userId;
        try {
            stringRedisTemplate.opsForSet().remove(userRefreshKey, refreshKey);
        } catch (NonTransientDataAccessException re) {
            log.warn("[Auth] refreshToken 反向映射解绑失败（非致命），userId={}, cause={}", userId, re.getMessage());
        }

        AuthUser user = authUserMapper.selectById(userId);
        if (user == null) {
            log.warn("[Auth] refreshToken 用户不存在，userId={}", userId);
            throw new AuthException(BizCode.AUTH_REFRESH_TOKEN_INVALID);
        }
        if (user.getStatus() == null || UserStatus.NORMAL != user.getStatus()) {
            log.warn("[Auth] refreshToken 用户已禁用，userId={}, status={}", userId, user.getStatus());
            cleanupAllRefreshTokensForUser(userId);
            throw new AuthException(BizCode.AUTH_REFRESH_TOKEN_INVALID);
        }

        List<String> roleCodes = getRoleCodesSafe(userId);
        List<String> perms = roleCodes.contains(CommonConstants.SUPER_ADMIN_ROLE_CODE)
                ? List.of(CommonConstants.SUPER_ADMIN_PERMS)
                : List.of();
        return doLogin(user, AuthConstants.LOGIN_TOKEN_TIMEOUT_SECONDS, LoginTypeEnum.LOGIN,
                ip, userAgent, roleCodes, perms);
    }

    /**
     * 销毁指定用户的全部 Refresh Token：
     * <ol>
     *   <li>从反向映射 Set 取出所有 refreshKey（auth:oauth2:refresh:xxx）；</li>
     *   <li>批量 delete 所有 refreshKey；</li>
     *   <li>删除反向映射 Set 本身。</li>
     * </ol>
     * 任何 Redis 访问异常降级为记录日志（避免会话清理失败中断 logout 主流程）。
     *
     * @param userId 用户 ID（非登录态 kickout(userId) 调用场景也有效）
     */
    private void cleanupAllRefreshTokensForUser(Long userId) {
        if (userId == null) {
            return;
        }
        String userRefreshKey = AuthConstants.USER_REFRESH_TOKENS_PREFIX + userId;
        try {
            Set<String> refreshKeys = stringRedisTemplate.opsForSet().members(userRefreshKey);
            if (refreshKeys != null && !refreshKeys.isEmpty()) {
                stringRedisTemplate.delete(new ArrayList<>(refreshKeys));
            }
            stringRedisTemplate.delete(userRefreshKey);
        } catch (NonTransientDataAccessException re) {
            log.warn("[Auth] 清理用户 Refresh Token 集合失败，userId={}, cause={}", userId, re.getMessage());
        }
    }

    private Long getDefaultUserRoleIdWithCache() {
        long now = System.currentTimeMillis();
        if (cachedDefaultRoleId != null && now < defaultRoleIdCacheUntil) {
            return cachedDefaultRoleId;
        }
        Long roleId;
        try {
            roleId = userRpcService.getDefaultUserRoleId();
        } catch (RpcException e) {
            log.warn("获取默认注册角色ID RPC失败，降级提示系统繁忙", e);
            throw new AuthException(BizCode.RPC_ERROR, "系统繁忙，注册暂不可用，请稍后重试");
        }
        if (roleId == null) {
            roleId = CommonConstants.USER_ROLE_ID;
        }
        cachedDefaultRoleId = roleId;
        defaultRoleIdCacheUntil = now + DEFAULT_ROLE_CACHE_TTL_MS;
        return roleId;
    }

    private List<String> getRoleCodesSafe(Long userId) {
        try {
            List<String> result = userRpcService.getRoleCodes(userId);
            return result != null ? result : Collections.emptyList();
        } catch (RpcException e) {
            log.warn("查询用户角色RPC失败，降级为空角色，userId={}", userId, e);
            return Collections.emptyList();
        }
    }

    private String maskEmail(String email) {
        if (!StringUtils.hasText(email) || !email.contains("@")) {
            return email;
        }
        int at = email.indexOf("@");
        String prefix = email.substring(0, at);
        String maskedPrefix = prefix.isEmpty() ? ""
                : prefix.charAt(0) + "*".repeat(Math.max(0, prefix.length() - 1));
        return maskedPrefix + email.substring(at);
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.length() < PHONE_MIN_LEN) {
            return phone;
        }
        return phone.substring(0, PHONE_HEAD_LEN) + "****"
            + phone.substring(phone.length() - PHONE_TAIL_LEN);
    }
}
