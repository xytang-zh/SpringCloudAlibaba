package com.xytang.common.satoken.dao;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.dao.SaTokenDaoDefaultImpl;
import com.xytang.common.core.constant.HeaderConstants;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 网关统一鉴权模式的信任 DAO（业务服务用）。
 *
 * <p>背景：网关已用 SaReactorFilter 校验 Token，业务服务不再校验 Token，改为信任网关透传的
 * {@code X-Login-Id} 头还原登录态。本 DAO 在业务服务配置 {@code sa-token.token-name: X-Login-Id}
 * 时激活（替换默认 Redis DAO），token→loginId 反查直接返回 X-Login-Id 值。</p>
 *
 * <p>限制：业务服务不执行登录（登录在 auth 服务），本 DAO 的内存化不影响正常 RBAC 校验；
 * 若业务服务需要 Sa-Session 持久化，应改用继承 Redis DAO 的变体。</p>
 */
@Primary
@Component
@ConditionalOnProperty(name = "sa-token.token-name", havingValue = "X-Login-Id")
public class XLoginIdTrustDao extends SaTokenDaoDefaultImpl {

    /** token 映射 key 的标记（splicingKeyTokenValue 拼接为 {tokenName}:{loginType}:token:{token}） */
    private static final String TOKEN_KEY_MARK = ":token:";

    /**
     * 覆写 token→loginId 反查：请求带 {@code X-Login-Id} 头时直接返回该值（网关已校验，信任）。
     *
     * @param key 拼接后的 key
     * @return loginId 字符串
     */
    @Override
    public String get(String key) {
        if (key != null && key.contains(TOKEN_KEY_MARK) && hasXLoginId()) {
            return currentLoginId();
        }
        return super.get(key);
    }

    /**
     * 当前请求是否携带 {@code X-Login-Id} 头。
     *
     * @return true=已透传
     */
    private boolean hasXLoginId() {
        return SaManager.getSaTokenContext() != null
            && StringUtils.hasText(SaHolder.getRequest().getHeader(HeaderConstants.X_LOGIN_ID));
    }

    /**
     * 读取当前请求的 {@code X-Login-Id} 头值（即 loginId）。
     *
     * @return loginId
     */
    private String currentLoginId() {
        return SaHolder.getRequest().getHeader(HeaderConstants.X_LOGIN_ID);
    }
}