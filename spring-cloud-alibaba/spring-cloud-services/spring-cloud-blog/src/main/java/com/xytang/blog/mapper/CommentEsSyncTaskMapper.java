package com.xytang.blog.mapper;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.blog.entity.CommentEsSyncTask;
import org.apache.ibatis.annotations.Mapper;

/**
 * ES 同步任务 Mapper（comment 侧，PG 库 spring-cloud-comment）。
 *
 * <p>合并后与 article 侧的 {@code ArticleEsSyncTaskMapper} 同名，为避免 Spring Bean 名冲突
 * 以 {@code CommentEsSyncTaskMapper} 命名区分。TASK-01 写入侧：评论同步 ES 失败时 insert pending 记录。
 * TASK-02 的 XXL-JOB 补偿任务在 comment 侧需另建 PG 方言扫描 SQL（本 Mapper 仅提供基础 CRUD）。</p>
 */
@Mapper
@DS("comment")
public interface CommentEsSyncTaskMapper extends BaseMapper<CommentEsSyncTask> {
}