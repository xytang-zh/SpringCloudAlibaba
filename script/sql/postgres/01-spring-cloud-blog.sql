-- ============================================================
-- 01-spring-cloud-blog.sql：PostgreSQL 评论库初始化（docker init 统一管理）
-- 变更（openspec/changes/infra-docker-managed）：库名 spring-cloud-comment → spring-cloud-blog
--   （库名=服务名，与 MySQL 侧 blog 库各引擎内同名）；建表由 blog 服务 Flyway 移入 docker-initdb
-- 内容：建 spring-cloud-blog 库 + 评论三表（取自已删的 blog 服务 PG 迁移 V1.0.0）
-- 挂载位置：script/sql/postgres/ → PG 容器 docker-entrypoint-initdb.d（01 号）
-- 库名含连字符，PostgreSQL 必须用双引号包裹标识符
-- ============================================================

-- 客户端编码兜底：容器内 psql 默认 client_encoding 跟随数据库 UTF8，显式声明防止环境差异
-- （如 LANG=C）导致中文注释/数据乱码，修复见 openspec/changes/fix-db-chinese-garbled
SET client_encoding TO 'UTF8';

CREATE DATABASE "spring-cloud-blog" ENCODING 'UTF8';

\connect "spring-cloud-blog"

-- ============================================================
-- spring-cloud-blog 评论域初始化脚本（V1.0.0 全新初始化，PostgreSQL 方言）
-- 变更（openspec/changes/adjust-db-schema）：
--   1. 库名=模块名：本脚本运行于 spring-cloud-blog 库（blog 服务 comment 数据源）
--   2. 表前缀统一 blog_：t_comment→blog_comment、t_comment_like→blog_comment_like、es_sync_task→blog_es_sync_task
-- 说明：本脚本由 docker-initdb 于 PG 容器首次启动时执行（建表改由 Docker 统一管理）；
--       使用标准 SQL / PG 方言，禁止 MySQL 私有语法（DATETIME、列注释、utf8mb4）
-- ============================================================

-- ===== 1. blog_comment 评论表 =====
CREATE TABLE IF NOT EXISTS blog_comment (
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
    status            VARCHAR(16)   NOT NULL DEFAULT 'PENDING',
    ip                VARCHAR(64)   NULL,
    user_agent        VARCHAR(255)  NULL,
    likes             BIGINT        NOT NULL DEFAULT 0,
    create_time       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version           INT           NOT NULL DEFAULT 0,
    deleted           SMALLINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
);

COMMENT ON TABLE  blog_comment IS '博客评论表';
COMMENT ON COLUMN blog_comment.id                IS '主键 ID（雪花 ID）';
COMMENT ON COLUMN blog_comment.article_id        IS '所属文章 ID（blog_article.id）';
COMMENT ON COLUMN blog_comment.article_title     IS '所属文章标题（冗余，便于我的评论展示）';
COMMENT ON COLUMN blog_comment.user_id           IS '评论者 ID（system_user.id）';
COMMENT ON COLUMN blog_comment.nickname          IS '评论者昵称（冗余）';
COMMENT ON COLUMN blog_comment.avatar            IS '评论者头像（冗余）';
COMMENT ON COLUMN blog_comment.parent_id         IS '父评论 ID（0=一级评论）';
COMMENT ON COLUMN blog_comment.reply_to_id       IS '被回复评论 ID（0=无）';
COMMENT ON COLUMN blog_comment.reply_to_nickname IS '被回复评论者昵称（冗余）';
COMMENT ON COLUMN blog_comment.content           IS '评论内容（过滤后纯文本）';
COMMENT ON COLUMN blog_comment.status            IS '状态：PENDING=待审核 APPROVED=已审核 REJECTED=已驳回 DELETED=已删除';
COMMENT ON COLUMN blog_comment.ip                IS '评论者 IP';
COMMENT ON COLUMN blog_comment.user_agent        IS '评论者 UA';
COMMENT ON COLUMN blog_comment.likes             IS '点赞数';
COMMENT ON COLUMN blog_comment.create_time       IS '创建时间';
COMMENT ON COLUMN blog_comment.update_time       IS '更新时间';
COMMENT ON COLUMN blog_comment.version           IS '乐观锁版本号';
COMMENT ON COLUMN blog_comment.deleted           IS '逻辑删除：0=未删 1=已删';

CREATE INDEX idx_comment_article_status ON blog_comment (article_id, status);
CREATE INDEX idx_comment_user            ON blog_comment (user_id);
CREATE INDEX idx_comment_parent          ON blog_comment (parent_id);

-- ===== 2. blog_comment_like 评论点赞表（comment_id + user_id 唯一，保证幂等） =====
CREATE TABLE IF NOT EXISTS blog_comment_like (
    id          BIGINT      NOT NULL,
    comment_id  BIGINT      NOT NULL,
    user_id     BIGINT      NOT NULL,
    create_time TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_comment_like UNIQUE (comment_id, user_id)
);

COMMENT ON TABLE  blog_comment_like IS '评论点赞记录表';
COMMENT ON COLUMN blog_comment_like.id          IS '主键 ID（雪花 ID）';
COMMENT ON COLUMN blog_comment_like.comment_id  IS '评论 ID（blog_comment.id）';
COMMENT ON COLUMN blog_comment_like.user_id     IS '点赞用户 ID（system_user.id）';
COMMENT ON COLUMN blog_comment_like.create_time IS '点赞时间';

CREATE INDEX idx_comment_like_user ON blog_comment_like (user_id);

-- ===== 3. blog_es_sync_task 评论 ES 同步兜底表（原 es_sync_task） =====
-- 评论写入 ES 失败时落 pending 记录，由 XXL-JOB 补偿任务按 sync_status/retry_count 重试
CREATE TABLE IF NOT EXISTS blog_es_sync_task (
    id          BIGINT       NOT NULL PRIMARY KEY,
    biz_type    VARCHAR(20)  NOT NULL,
    biz_id      BIGINT       NOT NULL,
    action      VARCHAR(10)  NOT NULL,
    sync_status VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    retry_count INT          NOT NULL DEFAULT 0,
    last_error  VARCHAR(500),
    create_time TIMESTAMP    NOT NULL,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE  blog_es_sync_task IS '评论 ES 同步任务表（本地消息表兜底）';
COMMENT ON COLUMN blog_es_sync_task.id          IS '雪花 ID';
COMMENT ON COLUMN blog_es_sync_task.biz_type    IS '业务类型：article / comment';
COMMENT ON COLUMN blog_es_sync_task.biz_id      IS '业务主键（评论 ID）';
COMMENT ON COLUMN blog_es_sync_task.action      IS '动作：CREATE / UPDATE / DELETE';
COMMENT ON COLUMN blog_es_sync_task.sync_status IS '同步状态：PENDING=待同步 SUCCESS=已同步 FAILED=同步失败';
COMMENT ON COLUMN blog_es_sync_task.retry_count IS '重试次数';
COMMENT ON COLUMN blog_es_sync_task.last_error  IS '最近一次失败原因';
COMMENT ON COLUMN blog_es_sync_task.create_time IS '创建时间';
COMMENT ON COLUMN blog_es_sync_task.update_time IS '更新时间';

CREATE INDEX IF NOT EXISTS idx_sync_status_time ON blog_es_sync_task (sync_status, create_time);
CREATE INDEX IF NOT EXISTS idx_sync_biz ON blog_es_sync_task (biz_type, biz_id);

-- ============================================================
-- 状态字段枚举化迁移 SQL（变更 enum-typed-status-fields，已初始化环境重放后需手动执行）：
-- ALTER TABLE blog_comment ALTER COLUMN status TYPE VARCHAR(16);
-- ALTER TABLE blog_comment ALTER COLUMN status SET DEFAULT 'PENDING';
-- UPDATE blog_comment SET status = CASE status WHEN '1' THEN 'PENDING' WHEN '2' THEN 'APPROVED' WHEN '3' THEN 'REJECTED' WHEN '4' THEN 'DELETED' END;
-- ALTER TABLE blog_es_sync_task ALTER COLUMN sync_status TYPE VARCHAR(16);
-- ALTER TABLE blog_es_sync_task ALTER COLUMN sync_status SET DEFAULT 'PENDING';
-- UPDATE blog_es_sync_task SET sync_status = CASE sync_status WHEN '0' THEN 'PENDING' WHEN '1' THEN 'SUCCESS' WHEN '2' THEN 'FAILED' END;
-- （注意：UPDATE 需在 ALTER 之后执行，且先于新代码发布）
-- ============================================================