package com.xytang.common.satoken.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Sa-Token 注解拦截器注册（业务服务用）。
 *
 * <p>注册 {@link SaInterceptor} 使 {@code @SaCheckRole} / {@code @SaCheckPermission} 注解生效。
 * 登录态来源：登录走 auth 服务（真实 Token）；经网关转发的请求由 X-Login-Id 还原（XLoginIdTrustDao）。</p>
 */
@Configuration
public class SaTokenMvcConfig implements WebMvcConfigurer {

    /**
     * 注册 Sa-Token 注解拦截器到所有路径。
     *
     * @param registry 拦截器注册器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor()).addPathPatterns("/**");
    }
}