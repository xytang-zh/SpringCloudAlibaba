package com.xytang.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 网关鉴权白名单配置（读取：Nacos {@code spring-cloud-gateway.yaml} 中 {@code gateway.security.*}）。
 *
 * <p>被 {@link SaAuthConfig} 消费：命中白名单的请求跳过 Token 校验（登录/验证码/公开浏览/文档/健康检查）。</p>
 */
@Data
@ConfigurationProperties(prefix = "gateway.security")
public class IgnorePathsProperties {

    /** 匿名白名单路径（Ant 风格，如 /api/auth/**） */
    private List<String> ignorePaths = new ArrayList<>();
}