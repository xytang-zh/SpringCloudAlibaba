package com.xytang.blog;

import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 博客业务域服务启动类。
 *
 * <p>由原 {@code spring-cloud-article}（文章域）与 {@code spring-cloud-comment}（评论域）合并而来，
 * 承载博客内容与社区互动：文章/分类/标签/互动（MySQL master 数据源）、评论/删除处置（PG comment 数据源）、
 * 全文检索（ES 双索引）与定时任务（XXL-JOB sca-blog）。</p>
 *
 * <p>社交模块（关注/站内消息）于数据库结构调整时由 system 迁入。
 * 代码统一按技术分层平铺于 com.xytang.blog 顶级包下（controller/service/mapper/entity/dto/vo 等）。</p>
 */
@SpringBootApplication(scanBasePackages = {"com.xytang.blog", "com.xytang.common"})
@EnableDiscoveryClient
@EnableDubbo
@EnableScheduling
@MapperScan("com.xytang.blog.mapper")
public class SpringCloudBlogApplication {

    public static void main(String[] args) {
        SpringApplication.run(SpringCloudBlogApplication.class, args);
    }
}