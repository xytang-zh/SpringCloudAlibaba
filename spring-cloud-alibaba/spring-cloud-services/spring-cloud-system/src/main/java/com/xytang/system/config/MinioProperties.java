package com.xytang.system.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MinIO 对象存储配置项。
 *
 * <p>读取配置：Nacos {@code spring-cloud-system.yaml} 中 {@code minio.*}，由 Spring 自动装配注入。
 * endpoint 为前端可访问的 MinIO 地址，上传后拼接出可访问的图片 URL。</p>
 */
@Data
@ConfigurationProperties(prefix = "minio")
public class MinioProperties {

    /** MinIO 服务访问地址（如 http://127.0.0.1:9000） */
    private String endpoint;

    /** 访问密钥（AccessKey） */
    private String accessKey;

    /** 访问密钥（SecretKey） */
    private String secretKey;

    /** 默认存储桶（如 sca-chat，私有信图片） */
    private String bucket;
}