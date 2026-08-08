package com.xytang.system.config;

import io.minio.MinioClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MinIO 客户端装配。
 *
 * <p>按 {@link MinioProperties} 创建 {@link MinioClient}，供文件上传服务使用；
 * endpoint/凭据来自 Nacos {@code spring-cloud-system.yaml} 的 {@code minio.*}。</p>
 */
@Configuration
@EnableConfigurationProperties(MinioProperties.class)
public class MinioConfig {

    /**
     * 构建 MinIO 客户端。
     *
     * @param properties MinIO 配置
     * @return MinIO 客户端
     */
    @Bean
    public MinioClient minioClient(MinioProperties properties) {
        return MinioClient.builder()
                .endpoint(properties.getEndpoint())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .build();
    }
}