package com.xytang.gateway.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * 网关鉴权配置入口。
 *
 * <p>注册 {@link IgnorePathsProperties}（白名单），实际鉴权由
 * {@code com.xytang.gateway.filter.SaAuthWebFilter}（全局 WebFilter）执行。</p>
 */
@Configuration
@EnableConfigurationProperties(IgnorePathsProperties.class)
public class SaAuthConfig {

}