-- ============================================================
-- 05-sca-blog-tables.sql：spring-cloud-blog 库业务表（docker init 统一管理）
-- 变更（openspec/changes/infra-docker-managed）：建表由 blog 服务 Flyway 移入 docker-initdb
-- 内容整合自 blog 服务原 MySQL 迁移 V1.0.0__init_blog_tables.sql（blog_* 六表）
-- ============================================================

-- 连接字符集显式 utf8mb4：容器内 mysql 客户端默认连接字符集为 latin1（无 LANG 环境），
-- 缺此声明时本脚本全部中文 DDL 注释会被按 latin1 读再存，产生双重编码乱码
-- （与 02/03/06/07 脚本对齐，修复见 openspec/changes/fix-db-chinese-garbled）
SET NAMES utf8mb4;

USE `spring-cloud-blog`;

-- ============================================================
-- spring-cloud-blog 博客内容域初始化脚本（V1.0.0 全新初始化）
-- 变更（openspec/changes/adjust-db-schema）：
--   1. 库名=模块名：本脚本运行于 spring-cloud-blog 库（blog 服务 master 数据源）
--   2. 表前缀统一 blog_：t_article→blog_article、t_like_record→blog_like、t_favorite→blog_favorite、
--      es_sync_task→blog_es_sync_task
--   3. 社交表迁入：t_follow/t_message 由 system 服务迁入本库，改名 blog_follow/blog_message
--   4. 删除冗余表：portal_content（CMS 遗留，无任何代码消费）
--   5. 评论表（blog_comment/blog_comment_like/blog_es_sync_task）在 PG 侧，见 db/migration/postgres/
--   6. 变更（openspec/changes/remove-chat-column-subscription）：移除专栏表（blog_column/blog_column_subscribe）、
--      私信表（blog_chat_conversation/blog_chat_message）与 blog_article.column_id 字段
-- 说明：本脚本由 BlogFlywayConfig MySQL 侧 Flyway 执行（history 表 flyway_schema_history_blog）
-- ============================================================

-- ===== 1. blog_article 文章表 =====
CREATE TABLE IF NOT EXISTS blog_article (
    id           BIGINT          NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    title        VARCHAR(128)    NOT NULL                          COMMENT '标题',
    summary      VARCHAR(512)    NULL                              COMMENT '摘要',
    content_md   MEDIUMTEXT      NOT NULL                          COMMENT 'Markdown 正文',
    status       SMALLINT        NOT NULL DEFAULT 1                COMMENT '状态：1=草稿 2=待审核 3=已发布 4=已驳回',
    author_id    BIGINT          NOT NULL                          COMMENT '作者 ID（system_user.id，逻辑引用）',
    slug         VARCHAR(255)    NULL                              COMMENT 'URL 友好标识（唯一）',
    cover_image  VARCHAR(255)    NULL                              COMMENT '封面图 URL',
    views        BIGINT          NOT NULL DEFAULT 0                COMMENT '阅读量（Redis 计数 + XXL-JOB 定时回写）',
    likes        BIGINT          NOT NULL DEFAULT 0                COMMENT '点赞数（冗余计数）',
    favorites    BIGINT          NOT NULL DEFAULT 0                COMMENT '收藏数（冗余计数）',
    comments     BIGINT          NOT NULL DEFAULT 0                COMMENT '评论数（PG 评论审核通过后 Redis 计数回写）',
    publish_time DATETIME        NULL                              COMMENT '发布时间',
    create_time  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    version      INT             NOT NULL DEFAULT 0                COMMENT '乐观锁版本号',
    deleted      SMALLINT        NOT NULL DEFAULT 0                COMMENT '逻辑删除：0=未删 1=已删',
    PRIMARY KEY (id),
    UNIQUE KEY uk_article_slug (slug),
    KEY idx_article_status_publish (status, publish_time),
    KEY idx_article_author (author_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '博客文章表';

-- ===== 2. blog_like 文章点赞记录表（article_id + user_id 唯一，保证点赞幂等，原 t_like_record） =====
CREATE TABLE IF NOT EXISTS blog_like (
    id          BIGINT      NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    article_id  BIGINT      NOT NULL                          COMMENT '被点赞的文章 ID（blog_article.id）',
    user_id     BIGINT      NOT NULL                          COMMENT '点赞用户 ID（system_user.id，逻辑引用）',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_like_article_user (article_id, user_id),
    KEY idx_like_record_user (user_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '文章点赞记录表';

-- ===== 3. blog_favorite 文章收藏记录表（article_id + user_id 唯一，保证收藏幂等，原 t_favorite） =====
CREATE TABLE IF NOT EXISTS blog_favorite (
    id          BIGINT      NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    article_id  BIGINT      NOT NULL                          COMMENT '被收藏的文章 ID（blog_article.id）',
    user_id     BIGINT      NOT NULL                          COMMENT '收藏用户 ID（system_user.id，逻辑引用）',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_favorite_article_user (article_id, user_id),
    KEY idx_favorite_user (user_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '文章收藏记录表';

-- ===== 4. blog_follow 关注关系表（follower_id + followee_id 唯一，保证幂等，原 t_follow 由 system 迁入） =====
CREATE TABLE IF NOT EXISTS blog_follow (
    id          BIGINT   NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    follower_id BIGINT   NOT NULL                          COMMENT '关注者（粉丝）用户 ID（system_user.id，逻辑引用）',
    followee_id BIGINT   NOT NULL                          COMMENT '被关注者用户 ID（system_user.id，逻辑引用）',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '关注时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_follow (follower_id, followee_id),
    KEY idx_follow_followee (followee_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '用户关注关系表（社交模块，归 blog）';

-- ===== 5. blog_message 站内消息通知表（原 t_message 由 system 迁入） =====
CREATE TABLE IF NOT EXISTS blog_message (
    id           BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    receiver_id  BIGINT       NOT NULL                          COMMENT '接收方用户 ID（被通知人）',
    sender_id    BIGINT       NOT NULL                          COMMENT '触发方用户 ID（谁产生的行为）',
    event_type   VARCHAR(32)  NOT NULL                          COMMENT '事件类型：COMMENT/REPLY/LIKE/FAVORITE/FOLLOW',
    target_type  VARCHAR(32)  NOT NULL                          COMMENT '目标类型：ARTICLE/USER',
    target_id    BIGINT       NOT NULL                          COMMENT '目标 ID（文章/用户 雪花 ID）',
    target_title VARCHAR(255) NULL                              COMMENT '目标摘要（文章标题），用于消息列表展示',
    is_read      TINYINT(1)   NOT NULL DEFAULT 0                COMMENT '是否已读：0=未读 1=已读',
    created_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '消息生成时间',
    PRIMARY KEY (id),
    KEY idx_receiver_read_time (receiver_id, is_read, created_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '站内消息通知表（社交模块，归 blog）';

-- ===== 6. blog_es_sync_task 文章 ES 同步兜底表（原 es_sync_task） =====
-- 文章写入 ES 失败时落 pending 记录，由 XXL-JOB 补偿任务按 sync_status/retry_count 重试
CREATE TABLE IF NOT EXISTS blog_es_sync_task (
    id          BIGINT       NOT NULL                          COMMENT '雪花 ID',
    biz_type    VARCHAR(20)  NOT NULL                          COMMENT '业务类型：article / comment',
    biz_id      BIGINT       NOT NULL                          COMMENT '业务主键（文章 ID）',
    action      VARCHAR(10)  NOT NULL                          COMMENT '动作：CREATE / UPDATE / DELETE',
    sync_status TINYINT      NOT NULL DEFAULT 0                COMMENT '同步状态：0=pending 1=success 2=failed',
    retry_count INT          NOT NULL DEFAULT 0                COMMENT '重试次数',
    last_error  VARCHAR(500) NULL                              COMMENT '最近一次失败原因',
    create_time DATETIME     NOT NULL                          COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_sync_status_time (sync_status, create_time),
    KEY idx_sync_biz (biz_type, biz_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '文章 ES 同步任务表（本地消息表兜底）';