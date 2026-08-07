package com.xytang.comment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.xytang.comment.entity.EsSyncTask;
import org.apache.ibatis.annotations.Mapper;

/**
 * ES 同步任务 Mapper（comment 侧，PG 库 sca_comment）。
 *
 * <p>TASK-01 写入侧：评论同步 ES 失败时 insert pending 记录。
 * TASK-02 的 XXL-JOB 补偿任务在 comment 侧需另建 PG 方言扫描 SQL（本 Mapper 仅提供基础 CRUD）。</p>
 */
@Mapper
public interface EsSyncTaskMapper extends BaseMapper<EsSyncTask> {
}