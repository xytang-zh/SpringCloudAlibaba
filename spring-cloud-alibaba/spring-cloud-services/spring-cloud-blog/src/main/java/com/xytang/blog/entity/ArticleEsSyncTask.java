package com.xytang.blog.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xytang.blog.enums.SyncStatus;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * ES 同步任务实体（本地消息表 blog_es_sync_task，写入 + 补偿消费）。
 *
 * <p>表由 TASK-01 的迁移脚本创建：文章/评论写库后同步 ES 失败时，本服务（TASK-01 写入侧）
 * 插入一条 pending 记录；TASK-02 的 XXL-JOB 补偿任务只读扫描重试（sync_status=0/2 且
 * retry_count 未达上限）。</p>
 *
 * <p>字段对齐共享契约：{@code biz_type}（article/comment）、{@code action}（CREATE/UPDATE/DELETE）、
 * {@code sync_status}（0=pending 1=success 2=failed）、{@code retry_count}（重试次数）、
 * {@code last_error}（最近失败原因）。</p>
 */
@Data
@TableName("blog_es_sync_task")
public class ArticleEsSyncTask implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 任务 ID（雪花 ID） */
    @TableId
    private Long id;

    /** 业务类型：article / comment */
    private String bizType;

    /** 业务主键（文章 ID / 评论 ID） */
    private Long bizId;

    /** 动作：CREATE / UPDATE / DELETE */
    private String action;

    /** 同步状态（SyncStatus 枚举：PENDING/SUCCESS/FAILED，存 VARCHAR 字符码） */
    private SyncStatus syncStatus;

    /** 重试次数 */
    private Integer retryCount;

    /** 最近一次失败原因 */
    private String lastError;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}