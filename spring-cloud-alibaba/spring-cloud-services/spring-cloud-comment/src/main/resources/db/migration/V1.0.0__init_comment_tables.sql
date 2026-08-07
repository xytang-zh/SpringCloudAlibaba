-- ============================================================
-- spring-cloud-comment 博客评论域初始化脚本（PostgreSQL 方言）
-- 由 Flyway 自动迁移执行（本阶段 spring.flyway.enabled=false，TASK-02 切 PG 数据源后置 true），目标库 sca_comment
-- 结构对齐 script/sql/postgres 版建表，字段语义与 MySQL 版 V1.0.0 一致
-- 注意：使用标准 SQL / PG 方言，禁止 MySQL 私有语法（DATETIME、列注释、utf8mb4）
-- ============================================================

-- ===== 1. t_comment 评论表 =====
CREATE TABLE IF NOT EXISTS t_comment (
    id                BIGINT        NOT NULL,
    article_id        BIGINT        NOT NULL,
    article_title     VARCHAR(128)  NOT NULL DEFAULT '',
    user_id           BIGINT        NOT NULL,
    nickname          VARCHAR(64)   NOT NULL DEFAULT '',
    avatar            VARCHAR(255)  NULL,
    parent_id         BIGINT        NOT NULL DEFAULT 0,
    reply_to_id       BIGINT        NOT NULL DEFAULT 0,
    reply_to_nickname VARCHAR(64)   NOT NULL DEFAULT '',
    content           VARCHAR(2000) NOT NULL,
    status            SMALLINT      NOT NULL DEFAULT 1,
    ip                VARCHAR(64)   NULL,
    user_agent        VARCHAR(255)  NULL,
    likes             BIGINT        NOT NULL DEFAULT 0,
    create_time       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version           INT           NOT NULL DEFAULT 0,
    deleted           SMALLINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

COMMENT ON TABLE  t_comment IS '博客评论表';
COMMENT ON COLUMN t_comment.id                IS '主键 ID（雪花 ID）';
COMMENT ON COLUMN t_comment.article_id        IS '所属文章 ID（t_article.id）';
COMMENT ON COLUMN t_comment.article_title     IS '所属文章标题（冗余，便于我的评论展示）';
COMMENT ON COLUMN t_comment.user_id           IS '评论者 ID（sys_user.id）';
COMMENT ON COLUMN t_comment.nickname          IS '评论者昵称（冗余）';
COMMENT ON COLUMN t_comment.avatar            IS '评论者头像（冗余）';
COMMENT ON COLUMN t_comment.parent_id         IS '父评论 ID（0=一级评论）';
COMMENT ON COLUMN t_comment.reply_to_id       IS '被回复评论 ID（0=无）';
COMMENT ON COLUMN t_comment.reply_to_nickname IS '被回复评论者昵称（冗余）';
COMMENT ON COLUMN t_comment.content           IS '评论内容（过滤后纯文本）';
COMMENT ON COLUMN t_comment.status            IS '状态：1=待审核 2=已审核 3=已驳回 4=已删除';
COMMENT ON COLUMN t_comment.ip                IS '评论者 IP';
COMMENT ON COLUMN t_comment.user_agent        IS '评论者 UA';
COMMENT ON COLUMN t_comment.likes             IS '点赞数';
COMMENT ON COLUMN t_comment.create_time       IS '创建时间';
COMMENT ON COLUMN t_comment.update_time       IS '更新时间';
COMMENT ON COLUMN t_comment.version           IS '乐观锁版本号';
COMMENT ON COLUMN t_comment.deleted           IS '逻辑删除：0=未删 1=已删';

CREATE INDEX idx_comment_article_status ON t_comment (article_id, status);
CREATE INDEX idx_comment_user            ON t_comment (user_id);
CREATE INDEX idx_comment_parent          ON t_comment (parent_id);

-- ===== 2. t_comment_like 评论点赞表（comment_id + user_id 唯一，保证幂等）=====
CREATE TABLE IF NOT EXISTS t_comment_like (
    id          BIGINT      NOT NULL,
    comment_id  BIGINT      NOT NULL,
    user_id     BIGINT      NOT NULL,
    create_time TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_comment_like UNIQUE (comment_id, user_id)
);

COMMENT ON TABLE  t_comment_like IS '评论点赞记录表';
COMMENT ON COLUMN t_comment_like.id          IS '主键 ID（雪花 ID）';
COMMENT ON COLUMN t_comment_like.comment_id  IS '评论 ID';
COMMENT ON COLUMN t_comment_like.user_id     IS '点赞用户 ID';
COMMENT ON COLUMN t_comment_like.create_time IS '点赞时间';

CREATE INDEX idx_comment_like_user ON t_comment_like (user_id);