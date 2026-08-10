// ============================================================
// MongoDB 库初始化：按职责拆两库四集合
// 变更（openspec/changes/infra-docker-managed）：
//   - 日志/行为埋点就近写入、跨服务共享 → spring-cloud-common 库
//       common_operation_log（操作日志）、common_behavior_trace（行为埋点）
//   - 博客内容 → spring-cloud-blog 库
//       blog_article_draft（文章草稿箱）、blog_article_browse_history（文章浏览历史）
// 挂载位置：script/sql/mongodb/ → MongoDB 容器 docker-entrypoint-initdb.d（01 号）
// 由 mongo 官方镜像在首次空库时以 mongosh 执行，需 root 权限（MONGO_INITDB_ROOT_USERNAME/PASSWORD）
// ============================================================

// ===== 1. spring-cloud-common 库：跨服务日志/埋点 =====
const commonDb = db.getSiblingDB('spring-cloud-common');

// 1.1 common_operation_log 操作日志集合
commonDb.createCollection('common_operation_log');
commonDb.common_operation_log.createIndex({ createTime: 1 }, { name: 'idx_create_time' });

// 1.2 common_behavior_trace 行为埋点集合
commonDb.createCollection('common_behavior_trace');
commonDb.common_behavior_trace.createIndex({ eventType: 1, createTime: -1 }, { name: 'idx_event_time' });

// ===== 2. spring-cloud-blog 库：博客草稿/浏览历史 =====
const blogDb = db.getSiblingDB('spring-cloud-blog');

// 2.1 blog_article_draft 文章草稿箱集合
blogDb.createCollection('blog_article_draft');
blogDb.blog_article_draft.createIndex({ authorId: 1, updateTime: -1 }, { name: 'idx_author_time' });

// 2.2 blog_article_browse_history 文章浏览历史集合
// 唯一索引 (userId, articleId, browseDate) 实现"同日去重"：同一天重复浏览命中索引更新 browseTime，跨天浏览生成新记录
blogDb.createCollection('blog_article_browse_history');
blogDb.blog_article_browse_history.createIndex(
  { userId: 1, articleId: 1, browseDate: 1 },
  { name: 'uk_user_article_date', unique: true }
);
blogDb.blog_article_browse_history.createIndex({ userId: 1, browseTime: -1 }, { name: 'idx_user_time' });

print('MongoDB collections initialized: spring-cloud-common.{common_operation_log, common_behavior_trace}, '
  + 'spring-cloud-blog.{blog_article_draft, blog_article_browse_history}');