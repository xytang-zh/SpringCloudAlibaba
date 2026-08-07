package com.xytang.auth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 超级管理员配置（明文存储于 Nacos {@code spring-cloud-auth.yaml} 服务级配置）。
 *
 * <p>读取链路：Spring Boot {@code ConfigurationPropertiesBinder} 在启动时按
 * {@code prefix = "security.super-admin"} 自动绑定 Nacos 拉取到的同名配置节点，
 * 完整 key 形如 {@code security.super-admin.username} / {@code security.super-admin.password}。
 * 配合 {@code @RefreshScope}，Nacos 配置变更后 Spring 会重建本 Bean，改配置即改凭据、无需重启。
 *
 * <p>学习项目特例：账号密码以明文存放于 Nacos 的 {@code security.super-admin.*}，
 * 不落 {@code sys_user} 表，避免管理员遗忘账号密码；改配置即改凭据。
 * 该特例已豁免 nacos-config spec 的"敏感凭据外置"条款，仅限超管凭据。
 *
 * <p>默认空串：未配置时 {@link #isEnabled()} 返回 false，超管通道不生效，
 * 登录流程回退普通数据库用户校验。
 */
@Data
@Component
@RefreshScope
@ConfigurationProperties(prefix = "security.super-admin")
public class SuperAdminProperties {

    /** 超级管理员用户名（如 root） */
    private String username = "";

    /** 超级管理员明文密码（如 Abcd1234）——学习项目明文存储，生产环境请评估风险 */
    private String password = "";

    /**
     * 超管通道是否启用：用户名与密码均已配置。
     *
     * @return true 表示已配置超管凭据，登录时优先走超管分支
     */
    public boolean isEnabled() {
        return StringUtils.hasText(username) && StringUtils.hasText(password);
    }
}