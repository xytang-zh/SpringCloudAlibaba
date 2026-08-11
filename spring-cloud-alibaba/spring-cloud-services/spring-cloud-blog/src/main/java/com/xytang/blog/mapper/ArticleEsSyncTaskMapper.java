package com.xytang.blog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.ArticleEsSyncTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * ES 同步任务 Mapper（只读消费 blog_es_sync_task 表）。
 *
 * <p>该表由 TASK-01 的 Flyway 创建，本 Mapper 只读不写建表。表可能不存在（TASK-01 未落地），
 * 补偿任务需先通过 {@link #countTableNamed(String)} 做存在性检查再扫描。</p>
 */
@Mapper
public interface ArticleEsSyncTaskMapper extends BaseMapper<ArticleEsSyncTask> {

    /**
     * 扫描待处理的补偿记录（sync_status=0/2 且重试次数未达上限）。
     *
     * @param limit 单批处理上限
     * @return 待重试记录列表
     */
    @Select("SELECT * FROM blog_es_sync_task WHERE sync_status IN ('PENDING', 'FAILED') AND retry_count < 5 "
            + "ORDER BY create_time ASC LIMIT #{limit}")
    List<ArticleEsSyncTask> selectPendingRetry(@Param("limit") int limit);

    /**
     * 检查指定表是否存在（information_schema，容忍 TASK-01 未建表）。
     *
     * @param tableName 表名
     * @return 存在返回 1，否则 0
     */
    @Select("SELECT COUNT(*) FROM information_schema.tables "
            + "WHERE table_schema = DATABASE() AND table_name = #{tableName}")
    int countTableNamed(@Param("tableName") String tableName);
}