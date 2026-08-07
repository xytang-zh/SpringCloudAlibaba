package com.xytang.common.xxljob.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * XXL-JOB 执行器配置属性（前缀 {@code xxl.job}）。
 *
 * <p>读取链路：Spring Boot {@code ConfigurationPropertiesBinder} 按 {@code prefix = "xxl.job"}
 * 自动绑定各服务「Nacos 服务级配置 spring-cloud-{svc}.yaml」的 {@code xxl.job.*} 节点，
 * 完整 key 树：{@code xxl.job.enabled} / {@code xxl.job.admin.addresses} /
 * {@code xxl.job.access-token} / {@code xxl.job.executor.appname} /
 * {@code xxl.job.executor.port} / {@code xxl.job.executor.log-path} /
 * {@code xxl.job.executor.log-retention-days}（camelCase 自动映射）。
 *
 * <p>与 {@code XxlJobAutoConfiguration} 搭配：Spring Boot 将 {@code xxl.job.*} 配置自动绑定到本类，
 * 避免自动装配方法参数过多（checkstyle ParameterNumber ≤ 7）。字段默认值均为开发环境友好值。
 */
@Data
@ConfigurationProperties(prefix = "xxl.job")
public class XxlJobProperties {

    /** 装配开关：置 false 可关闭执行器注册 */
    private boolean enabled = true;

    /** Admin 调度中心属性 */
    private Admin admin = new Admin();

    /** 执行器与 Admin 共享令牌（两端一致，默认空） */
    private String accessToken = "";

    /** 执行器属性 */
    private Executor executor = new Executor();

    /**
     * Admin 调度中心配置。
     */
    @Data
    public static class Admin {

        /** Admin 地址（多个用逗号分隔） */
        private String addresses = "";
    }

    /**
     * 执行器配置。
     */
    @Data
    public static class Executor {

        /** 执行器 appname（与 Admin 执行器管理中的 AppName 一致） */
        private String appname = "";

        /** 执行器 IP（留空自动探测） */
        private String ip = "";

        /** 执行器注册端口（0 表示自动扫描可达端口） */
        private int port = 0;

        /** 执行器对外地址（留空由 Admin 端根据注册信息回填） */
        private String address = "";

        /** 执行器任务日志目录 */
        private String logPath = "./logs/xxl-job/jobhandler";

        /** 执行器任务日志保留天数 */
        private int logRetentionDays = 30;
    }
}