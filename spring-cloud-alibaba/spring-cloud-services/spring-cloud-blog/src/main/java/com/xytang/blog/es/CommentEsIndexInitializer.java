package com.xytang.blog.es;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;

/**
 * ES 索引初始化与启动全量同步（comment 服务侧）。
 *
 * <p>启动时幂等创建 {@code blog_comment} 索引（已存在则跳过，不丢已有文档），
 * 随后按配置开关 {@code app.es.full-sync-on-start}（默认 true）决定是否全量灌入存量对外可见评论。
 * 全量同步放在索引创建之后，保证写入前索引与 ik 映射就绪。</p>
 */
@Slf4j
@Component("commentEsIndexInitializer")
@Order(1)
@RequiredArgsConstructor
public class CommentEsIndexInitializer implements ApplicationRunner {

    private final ElasticsearchOperations esOperations;
    private final CommentEsSyncService commentEsSyncService;

    // ${app.es.full-sync-on-start:true}：key=app.es.full-sync-on-start（来源：Nacos 服务级配置 spring-cloud-blog.yaml），
    // :true 为兜底值（未配置时默认全量同步）；启动时由 ApplicationRunner 读取
    @Value("${app.es.full-sync-on-start:true}")
    private boolean fullSyncOnStart;

    @Override
    public void run(@NonNull ApplicationArguments args) {
        IndexOperations indexOps = esOperations.indexOps(CommentIndex.class);
        if (indexOps.exists()) {
            log.info("[es] 索引 blog_comment 已存在，跳过创建");
        } else {
            indexOps.create();
            indexOps.putMapping();
            log.info("[es] 索引 blog_comment 创建完成（含 ik_max_word 分词映射）");
        }
        if (fullSyncOnStart) {
            commentEsSyncService.fullSync();
        } else {
            log.info("[es] app.es.full-sync-on-start=false，跳过启动全量同步");
        }
    }
}