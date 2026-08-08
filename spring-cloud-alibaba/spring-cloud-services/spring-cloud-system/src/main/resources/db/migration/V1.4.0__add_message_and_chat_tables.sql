-- ============================================================
-- spring-cloud-system V1.4.0：站内消息通知 + 私信 三张表
-- 执行方式：Flyway 自动迁移（启用 enabled=true，history 表 flyway_schema_history_system）
-- 目标库：sca_system（MySQL）
-- 说明：t_message 站内通知；t_chat_conversation 私信会话；t_chat_message 私信消息
-- ============================================================

-- ===== 1. t_message 站内消息通知表 =====
-- 六类社交事件（评论/回复/点赞/收藏/订阅专栏/关注）为接收方生成站内信；
-- receiver_id + is_read + created_time 复合索引支撑"我的消息列表 + 未读计数"查询
CREATE TABLE IF NOT EXISTS t_message (
    id           BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    receiver_id  BIGINT       NOT NULL                          COMMENT '接收方用户 ID（被通知人）',
    sender_id    BIGINT       NOT NULL                          COMMENT '触发方用户 ID（谁产生的行为）',
    event_type   VARCHAR(32)  NOT NULL                          COMMENT '事件类型：COMMENT/REPLY/LIKE/FAVORITE/SUBSCRIBE_COLUMN/FOLLOW',
    target_type  VARCHAR(32)  NOT NULL                          COMMENT '目标类型：ARTICLE/COLUMN/USER',
    target_id    BIGINT       NOT NULL                          COMMENT '目标 ID（文章/专栏/用户 雪花 ID）',
    target_title VARCHAR(255) DEFAULT NULL                      COMMENT '目标摘要（文章标题/专栏名称），用于消息列表展示',
    is_read      TINYINT(1)   NOT NULL DEFAULT 0                COMMENT '是否已读：0=未读 1=已读',
    created_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '消息生成时间',
    PRIMARY KEY (id),
    KEY idx_receiver_read_time (receiver_id, is_read, created_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- ===== 2. t_chat_conversation 私信会话表 =====
-- 会话双方按 userId 从小到大归一化（user_a < user_b），UNIQUE 保证同一对用户只有一条会话；
-- unread_a/unread_b 分别记录双方未读条数，last_message_* 冗余最近消息用于会话列表
CREATE TABLE IF NOT EXISTS t_chat_conversation (
    id               BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    user_a           BIGINT       NOT NULL                          COMMENT '会话方 A（userId 较小方）',
    user_b           BIGINT       NOT NULL                          COMMENT '会话方 B（userId 较大方）',
    last_message_id  BIGINT       DEFAULT NULL                      COMMENT '最近一条消息 ID（游标增量拉取起点）',
    last_message_time DATETIME    DEFAULT NULL                      COMMENT '最近消息时间（会话列表排序）',
    last_message_txt VARCHAR(255) DEFAULT NULL                      COMMENT '最近消息摘要（会话列表展示）',
    unread_a         INT          NOT NULL DEFAULT 0                COMMENT 'user_a 的未读条数',
    unread_b         INT          NOT NULL DEFAULT 0                COMMENT 'user_b 的未读条数',
    created_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '会话创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_conversation (user_a, user_b)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- ===== 3. t_chat_message 私信消息表 =====
-- msg_type：1=文本(content) 2=图片(image_url)；游标增量拉取以 id（雪花递增）为游标；
-- conversation_id + created_time 索引支撑会话内分页与增量查询
CREATE TABLE IF NOT EXISTS t_chat_message (
    id              BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID，兼作增量拉取游标）',
    conversation_id BIGINT       NOT NULL                          COMMENT '所属会话 ID（t_chat_conversation.id）',
    sender_id       BIGINT       NOT NULL                          COMMENT '发送方用户 ID',
    receiver_id     BIGINT       NOT NULL                          COMMENT '接收方用户 ID',
    msg_type        TINYINT      NOT NULL DEFAULT 1                COMMENT '消息类型：1=文本 2=图片',
    content         VARCHAR(2000) DEFAULT NULL                     COMMENT '文本内容（msg_type=1 时）',
    image_url       VARCHAR(255) DEFAULT NULL                      COMMENT '图片 URL（msg_type=2 时，MinIO 返回）',
    created_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间',
    PRIMARY KEY (id),
    KEY idx_conversation_time (conversation_id, created_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;