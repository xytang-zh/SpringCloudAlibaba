// ============================================================
// MongoDB sca_log 库初始化：操作日志 / 行为埋点 / 文章草稿箱 三集合
// 挂载位置：script/sql/mongodb/ → MongoDB 容器 docker-entrypoint-initdb.d（01 号）
// 由 mongo 官方镜像在首次空库时以 mongosh 执行，需 root 权限（MONGO_INITDB_ROOT_USERNAME/PASSWORD）
// ============================================================
const logDb = db.getSiblingDB('sca_log');

// ===== 1. operation_log 操作日志集合 =====
logDb.createCollection('operation_log');
logDb.operation_log.createIndex({ createTime: 1 }, { name: 'idx_create_time' });

// ===== 2. behavior_trace 行为埋点集合 =====
logDb.createCollection('behavior_trace');
logDb.behavior_trace.createIndex({ eventType: 1, createTime: -1 }, { name: 'idx_event_time' });

// ===== 3. article_draft 文章草稿箱集合 =====
logDb.createCollection('article_draft');
logDb.article_draft.createIndex({ authorId: 1, updateTime: -1 }, { name: 'idx_author_time' });

// ===== 4. article_browse_history 文章浏览历史集合 =====
// 唯一索引 (userId, articleId, browseDate) 实现"同日去重"：同一天重复浏览命中索引更新 browseTime，跨天浏览生成新记录
logDb.createCollection('article_browse_history');
logDb.article_browse_history.createIndex(
  { userId: 1, articleId: 1, browseDate: 1 },
  { name: 'uk_user_article_date', unique: true }
);
logDb.article_browse_history.createIndex({ userId: 1, browseTime: -1 }, { name: 'idx_user_time' });

print('sca_log collections initialized: operation_log / behavior_trace / article_draft / article_browse_history');