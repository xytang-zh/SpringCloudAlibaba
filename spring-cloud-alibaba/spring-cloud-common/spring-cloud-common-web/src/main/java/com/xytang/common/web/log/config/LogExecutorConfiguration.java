package com.xytang.common.web.log.config;

import com.xytang.common.mongo.writer.MongoLogWriter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 操作日志异步写入线程池配置。
 *
 * <p>仅当 classpath 存在 {@link MongoLogWriter}（即依赖 common-mongo）时提供，
 * 供 {@code OperationLogAspect} 异步写 MongoDB 使用，避免阻塞业务请求。
 * 线程池显式配置，禁止 {@code Executors.newXxx}。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(MongoLogWriter.class)
public class LogExecutorConfiguration {

    /** 核心线程数 */
    private static final int CORE_POOL_SIZE = 2;

    /** 最大线程数 */
    private static final int MAX_POOL_SIZE = 4;

    /** 队列容量 */
    private static final int QUEUE_CAPACITY = 1000;

    /**
     * 操作日志专用线程池。
     *
     * @return 线程池（队列满时由调用线程执行，保证日志不丢）
     */
    @Bean(name = "operationLogExecutor")
    @ConditionalOnMissingBean(name = "operationLogExecutor")
    public ThreadPoolTaskExecutor operationLogExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(CORE_POOL_SIZE);
        executor.setMaxPoolSize(MAX_POOL_SIZE);
        executor.setQueueCapacity(QUEUE_CAPACITY);
        executor.setThreadNamePrefix("op-log-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}