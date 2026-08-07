package com.xytang.common.mongo.config;

import com.xytang.common.mongo.writer.MongoLogWriter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.data.mongodb.core.MongoTemplate;

/**
 * MongoDB 公共能力自动装配。
 *
 * <p>依赖 {@code spring-boot-starter-data-mongodb} 的自动配置（MongoClient/MongoTemplate 由 Spring Boot 提供），
 * 本模块只补充 {@link MongoLogWriter} 写入封装。业务方加依赖 + 配置连接即可用，无需手动 {@code @Import}。
 *
 * <p>约束：{@code @ConditionalOnClass} 保证无 MongoDB 依赖时不装配；{@code @ConditionalOnMissingBean} 允许业务方覆盖。
 */
@AutoConfiguration
@ConditionalOnClass(MongoTemplate.class)
@ConditionalOnProperty(name = "spring.data.mongodb.uri")
public class MongoAutoConfiguration {

    private final MongoTemplate mongoTemplate;

    public MongoAutoConfiguration(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Bean
    @ConditionalOnMissingBean
    public MongoLogWriter mongoLogWriter() {
        return new MongoLogWriter(mongoTemplate);
    }
}