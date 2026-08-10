-- ============================================================
-- 05-sca-blog-tables.sql：spring-cloud-blog 库业务表（docker init 统一管理）
-- 变更（openspec/changes/infra-docker-managed）：建表由 blog 服务 Flyway 移入 docker-initdb
-- 内容整合自 blog 服务原 MySQL 迁移 V1.0.0__init_blog_tables.sql（blog_* 十表）
-- ============================================================

USE `spring-cloud-blog`;

-- ============================================================
-- spring-cloud-blog 博客内容域初始化脚本（V1.0.0 全新初始化）
-- 变更（openspec/changes/adjust-db-schema）：
--   1. 库名=模块名：本脚本运行于 spring-cloud-blog 库（blog 服务 master 数据源）
--   2. 表前缀统一 blog_：t_article→blog_article、t_like_record→blog_like、t_favorite→blog_favorite、
--      t_column→blog_column、t_column_subscribe→blog_column_subscribe、t_chat_conversation→blog_chat_conversation、
--      t_chat_message→blog_chat_message、es_sync_task→blog_es_sync_task
--   3. 社交表迁入：t_follow/b  t_message 由 system 服务迁入本库，改名 blog_follow/blog_message
--   4. 删除冗余表：portal_content（CMS 遗留，无任何代码消费）
--   5. 评论表（blog_comment/blog_comment_like/blog_es_sync_task）在 PG 侧，见 db/migration/postgres/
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
    column_id    BIGINT          NULL                              COMMENT '所属专栏 ID（blog_column.id，可空）',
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
    KEY idx_article_author (author_id),
    KEY idx_article_column (column_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '博客文章表';

-- ===== 2. blog_column 专栏表（用户自定义博客分类） =====
CREATE TABLE IF NOT EXISTS blog_column (
    id          BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    user_id     BIGINT       NOT NULL                          COMMENT '作者 ID（system_user.id，逻辑引用）',
    name        VARCHAR(64)  NOT NULL                          COMMENT '专栏名称',
    description VARCHAR(512) NULL                              COMMENT '专栏简介',
    cover_image VARCHAR(255) NULL                              COMMENT '封面图 URL',
    status      SMALLINT     NOT NULL DEFAULT 1                COMMENT '状态：1=正常 0=隐藏',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    version     INT          NOT NULL DEFAULT 0                COMMENT '乐观锁版本号',
    deleted     SMALLINT     NOT NULL DEFAULT 0                COMMENT '逻辑删除：0=未删 1=已删',
    PRIMARY KEY (id),
    KEY idx_column_user (user_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '专栏表';

-- ===== 3. blog_column_subscribe 专栏订阅表（user_id + column_id 唯一，保证幂等） =====
CREATE TABLE IF NOT EXISTS blog_column_subscribe (
    id          BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    user_id     BIGINT       NOT NULL                          COMMENT '订阅用户 ID',
    column_id   BIGINT       NOT NULL                          COMMENT '订阅专栏 ID',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '订阅时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sub_user_column (user_id, column_id),
    KEY idx_sub_column (column_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '专栏订阅表';

-- ===== 4. blog_like 文章点赞记录表（article_id + user_id 唯一，保证点赞幂等，原 t_like_record） =====
CREATE TABLE IF NOT EXISTS blog_like (
    id          BIGINT      NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    article_id  BIGINT      NOT NULL                          COMMENT '被点赞的文章 ID（blog_article.id）',
    user_id     BIGINT      NOT NULL                          COMMENT '点赞用户 ID（system_user.id，逻辑引用）',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_like_article_user (article_id, user_id),
    KEY idx_like_record_user (user_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '文章点赞记录表';

-- ===== 5. blog_favorite 文章收藏记录表（article_id + user_id 唯一，保证收藏幂等，原 t_favorite） =====
CREATE TABLE IF NOT EXISTS blog_favorite (
    id          BIGINT      NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    article_id  BIGINT      NOT NULL                          COMMENT '被收藏的文章 ID（blog_article.id）',
    user_id     BIGINT      NOT NULL                          COMMENT '收藏用户 ID（system_user.id，逻辑引用）',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_favorite_article_user (article_id, user_id),
    KEY idx_favorite_user (user_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '文章收藏记录表';

-- ===== 6. blog_follow 关注关系表（follower_id + followee_id 唯一，保证幂等，原 t_follow 由 system 迁入） =====
CREATE TABLE IF NOT EXISTS blog_follow (
    id          BIGINT   NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    follower_id BIGINT   NOT NULL                          COMMENT '关注者（粉丝）用户 ID（system_user.id，逻辑引用）',
    followee_id BIGINT   NOT NULL                          COMMENT '被关注者用户 ID（system_user.id，逻辑引用）',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '关注时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_follow (follower_id, followee_id),
    KEY idx_follow_followee (followee_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '用户关注关系表（社交模块，归 blog）';

-- ===== 7. blog_message 站内消息通知表（原 t_message 由 system 迁入） =====
CREATE TABLE IF NOT EXISTS blog_message (
    id           BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    receiver_id  BIGINT       NOT NULL                          COMMENT '接收方用户 ID（被通知人）',
    sender_id    BIGINT       NOT NULL                          COMMENT '触发方用户 ID（谁产生的行为）',
    event_type   VARCHAR(32)  NOT NULL                          COMMENT '事件类型：COMMENT/REPLY/LIKE/FAVORITE/SUBSCRIBE_COLUMN/FOLLOW',
    target_type  VARCHAR(32)  NOT NULL                          COMMENT '目标类型：ARTICLE/COLUMN/USER',
    target_id    BIGINT       NOT NULL                          COMMENT '目标 ID（文章/专栏/用户 雪花 ID）',
    target_title VARCHAR(255) NULL                              COMMENT '目标摘要（文章标题/专栏名称），用于消息列表展示',
    is_read      TINYINT(1)   NOT NULL DEFAULT 0                COMMENT '是否已读：0=未读 1=已读',
    created_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '消息生成时间',
    PRIMARY KEY (id),
    KEY idx_receiver_read_time (receiver_id, is_read, created_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '站内消息通知表（社交模块，归 blog）';

-- ===== 8. blog_chat_conversation 私信会话表（原 t_chat_conversation） =====
-- 会话双方按 userId 从小到大归一化（user_a < user_b），UNIQUE 保证同一对用户只有一条会话；
-- unread_a/unread_b 分别记录双方未读条数，last_message_* 冗余最近消息用于会话列表
CREATE TABLE IF NOT EXISTS blog_chat_conversation (
    id                BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    user_a            BIGINT       NOT NULL                          COMMENT '会话方 A（userId 较小方）',
    user_b            BIGINT       NOT NULL                          COMMENT '会话方 B（userId 较大方）',
    last_message_id   BIGINT       DEFAULT NULL                      COMMENT '最近一条消息 ID（游标增量拉取起点）',
    last_message_time DATETIME     DEFAULT NULL                      COMMENT '最近消息时间（会话列表排序）',
    last_message_txt  VARCHAR(255) DEFAULT NULL                      COMMENT '最近消息摘要（会话列表展示）',
    unread_a          INT          NOT NULL DEFAULT 0                COMMENT 'user_a 的未读条数',
    unread_b          INT          NOT NULL DEFAULT 0                COMMENT 'user_b 的未读条数',
    created_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '会话创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_conversation (user_a, user_b),
    KEY idx_user_a_time (user_a, last_message_time),
    KEY idx_user_b_time (user_b, last_message_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '私信会话表';

-- ===== 9. blog_chat_message 私信消息表（原 t_chat_message） =====
-- msg_type：1=文本(content) 2=图片(image_url)；游标增量拉取以 id（雪花递增）为游标
CREATE TABLE IF NOT EXISTS blog_chat_message (
    id              BIGINT        NOT NULL                          COMMENT '主键 ID（雪花 ID，兼作增量拉取游标）',
    conversation_id BIGINT        NOT NULL                          COMMENT '所属会话 ID（blog_chat_conversation.id）',
    sender_id       BIGINT        NOT NULL                          COMMENT '发送方用户 ID',
    receiver_id     BIGINT        NOT NULL                          COMMENT '接收方用户 ID',
    msg_type        TINYINT       NOT NULL DEFAULT 1                COMMENT '消息类型：1=文本 2=图片',
    content         VARCHAR(2000) DEFAULT NULL                      COMMENT '文本内容（msg_type=1 时）',
    image_url       VARCHAR(255)  DEFAULT NULL                      COMMENT '图片 URL（msg_type=2 时，MinIO 返回）',
    created_time    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
    PRIMARY KEY (id),
    KEY idx_conversation_time (conversation_id, created_time),
    KEY idx_conversation_id_id (conversation_id, id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '私信消息表';

-- ===== 10. blog_es_sync_task 文章 ES 同步兜底表（原 es_sync_task） =====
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