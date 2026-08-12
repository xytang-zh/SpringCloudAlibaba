-- ============================================================
-- 07-sca-seed.sql：种子数据（docker init 统一管理，首次启动自动执行）
-- 变更（openspec/changes/infra-docker-managed）：seed.sql 由手动执行并入 docker-initdb
-- 内容取自原 script/sql/mysql/seed.sql（跨 spring-cloud-system / spring-cloud-blog 两库）
-- ============================================================

-- ============================================================
-- sca-fullstack-lab 种子数据（用户中心 dashboard 测试用）
-- 前置条件：先清卷重建并启动基础设施（docker compose up -d），04 脚本已建表
-- 执行（必须 utf8mb4 连接，否则中文字符会被双重编码乱码；不指定目标库，脚本内 USE 切换）：
--   mysql -uroot -proot --default-character-set=utf8mb4 < script/sql/mysql/07-sca-seed.sql
-- 库划分：system 表在 spring-cloud-system 库，blog 表在 spring-cloud-blog 库
-- 库名含连字符，USE 语句必须用反引号包裹
-- 密码（Argon2id 哈希，与客户端 PasswordEncoder 参数一致：
--   salt=16B / key=32B / parallelism=2 / memory=16384KB / iterations=3）：
--   admin123 → Admin123456（唯一管理员）；alice01/bobuser/caroluser → Admin@123（user 角色）
-- 所有 INSERT 使用 ON DUPLICATE KEY UPDATE 保证可重复执行
-- ============================================================

-- 连接字符集显式 utf8mb4：客户端默认连接字符集因终端/工具而异，缺此声明时
-- UTF-8 源文件字节可能被按 latin1 解释存入 utf8mb4 列，产生双重编码乱码
SET NAMES utf8mb4;

-- ============================================================
-- 一、spring-cloud-system 库：用户（单角色 role_id）
-- 双角色由 docker init 的 04 脚本创建：admin(2)/user(3)
-- ============================================================
USE `spring-cloud-system`;

-- 1 admin123 已由 04 脚本初始化，这里覆盖密码为 Admin123456 的 Argon2id 哈希并赋 admin 角色
UPDATE system_user
SET password = '$argon2id$v=19$m=16384,t=3,p=2$zx2bSRcKPpsIMYQ8Y6cqEA$jty1y1lo9hXdDMUCKgRsDKER/pWtZwZDbcf9iL3FWp4',
    nickname = '管理员',
    bio = '平台管理员，负责内容审核与用户管理。',
    avatar = NULL,
    role_id = 2
WHERE id = 1;

-- 种子用户均为 user 角色（role_id=3），作者能力由 user 角色的菜单/权限点授予
INSERT INTO system_user (id, username, password, nickname, email, avatar, bio, role_id, status, create_time, update_time, version, deleted)
VALUES (2, 'alice01', '$argon2id$v=19$m=16384,t=3,p=2$6iTiCKg16AnK13FyBV2MNg$7vsVLOeqDEn1vLSDzZlvyEFWt9OEAhXqpV63ulf+qA0', 'Alice', 'alice@example.com', NULL, 'Spring Cloud Alibaba 实战爱好者，专注微服务与云原生。', 3, 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

INSERT INTO system_user (id, username, password, nickname, email, avatar, bio, role_id, status, create_time, update_time, version, deleted)
VALUES (3, 'bobuser', '$argon2id$v=19$m=16384,t=3,p=2$IYmhkACjzcQz00X+t51s0w$prL6eLnAhtjmidBqUaqIgofyleRHxZTadIGmzUc70dc', 'Bob', 'bob@example.com', NULL, '前端工程师，喜欢 Vue 与 TypeScript。', 3, 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

INSERT INTO system_user (id, username, password, nickname, email, avatar, bio, role_id, status, create_time, update_time, version, deleted)
VALUES (4, 'caroluser', '$argon2id$v=19$m=16384,t=3,p=2$AKQXgcnsnmvYGYOzPyvSDw$4NYeS6THMfs6hyqxN4hfXV7MmrgJh1CoZCAxySXqrg4', 'Carol', 'carol@example.com', NULL, '算法工程师，关注 AI 与分布式系统。', 3, 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ============================================================
-- 二、spring-cloud-blog 库：文章/点赞/收藏/关注
-- ============================================================
USE `spring-cloud-blog`;

-- 2. 文章（1001-1010 已发布，1011 草稿，1012 待审核）
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1001, 'Spring Cloud Alibaba 微服务骨架搭建', '# 微服务骨架\n\n## 网关\n- Spring Cloud Gateway\n- 路由与限流\n\n## 认证中心\n- Sa-Token\n- 验证码登录', 'PUBLISHED', 2, 'sca-microservice-skeleton', NULL, 1280, 156, 89, 24, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 20 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1002, 'Sa-Token 登录鉴权与验证码登录', '# 登录鉴权\n\n- 文字验证码生成与校验\n- 一次性消费与过期\n- 防账号枚举', 'PUBLISHED', 2, 'sa-token-login-with-captcha', NULL, 986, 123, 55, 18, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 15 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1003, 'Nacos 中配置热更新实践', '# 配置中心\n\n- Nacos 配置管理\n- @RefreshScope 动态刷新\n- 配置分层', 'PUBLISHED', 2, 'nacos-config-refresh', NULL, 756, 88, 41, 12, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 12 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1004, 'Docker 化部署 Spring Boot 服务', '# Docker 部署\n\n- 多阶段构建减小镜像\n- 健康检查\n- 日志挂载', 'PUBLISHED', 2, 'dockerize-spring-boot', NULL, 654, 77, 33, 9, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 10 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1005, 'Kubernetes 入门与资源清单', '# K8s 入门\n\n- Pod 与生命周期\n- Deployment 滚动更新\n- Service 负载均衡', 'PUBLISHED', 2, 'kubernetes-basics', NULL, 543, 66, 28, 7, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 8 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1006, 'Vue 3 组合式 API 实战', '# Vue 3 组合式 API\n\n- script setup 语法\n- 组合式函数复用\n- 与 Pinia 联动', 'PUBLISHED', 3, 'vue3-composition-api', NULL, 877, 110, 62, 15, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 18 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1007, 'Vite 构建优化与分包策略', '# Vite 构建优化\n\n- 手动分包\n- 按需加载\n- 构建缓存', 'PUBLISHED', 3, 'vite-build-optimization', NULL, 432, 55, 21, 6, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 6 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1008, 'Naive UI 主题定制与暗黑模式', '# Naive UI 主题\n\n- 主题变量\n- 暗黑模式\n- 动态切换', 'PUBLISHED', 3, 'naive-ui-theme', NULL, 321, 44, 17, 4, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 4 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1009, '大模型提示词工程实践', '# 提示词工程\n\n- 角色设定\n- 少样本示例\n- 输出约束', 'PUBLISHED', 4, 'prompt-engineering', NULL, 1120, 142, 78, 20, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 14 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1010, '分布式一致性算法概览', '# 分布式一致性\n\n- Raft 选举与日志复制\n- Paxos 两阶段提交\n- 应用于实践', 'PUBLISHED', 4, 'distributed-consensus', NULL, 689, 92, 47, 11, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 5 DAY), CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1011, '（草稿）Sentinel 限流熔断实战', '# Sentinel（草稿）\n\n- 限流规则\n- 熔断降级', 'DRAFT', 2, 'sentinel-draft', NULL, 0, 0, 0, 0, NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;
INSERT INTO blog_article (id, title, content_md, status, author_id, slug, cover_image, views, likes, favorites, comments, publish_time, create_time, update_time, version, deleted)
VALUES (1012, '（待审核）Redis 缓存穿透与击穿', '# Redis 缓存\n\n- 穿透与布隆过滤器\n- 击穿与互斥锁', 'PENDING', 4, 'redis-cache-penetration', NULL, 0, 0, 0, 0, NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- 3. 评论
-- 评论表在 PostgreSQL（spring-cloud-comment 库），本 MySQL 种子脚本不包含评论数据。

-- 4. 文章点赞（blog_like，原 t_like_record）
INSERT INTO blog_like (id, article_id, user_id, create_time) VALUES (5001, 1001, 3, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 5 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_like (id, article_id, user_id, create_time) VALUES (5002, 1001, 4, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 4 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_like (id, article_id, user_id, create_time) VALUES (5003, 1002, 3, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 3 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_like (id, article_id, user_id, create_time) VALUES (5004, 1006, 2, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 6 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_like (id, article_id, user_id, create_time) VALUES (5005, 1009, 2, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 2 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_like (id, article_id, user_id, create_time) VALUES (5006, 1009, 3, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 1 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_like (id, article_id, user_id, create_time) VALUES (5007, 1010, 3, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 1 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- 5. 文章收藏（blog_favorite，原 t_favorite）
INSERT INTO blog_favorite (id, article_id, user_id, create_time) VALUES (6001, 1001, 3, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 5 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_favorite (id, article_id, user_id, create_time) VALUES (6002, 1009, 3, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 4 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_favorite (id, article_id, user_id, create_time) VALUES (6003, 1006, 2, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 3 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_favorite (id, article_id, user_id, create_time) VALUES (6004, 1002, 4, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 2 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- 6. 关注关系（blog_follow，原 t_follow）
-- 2 关注 3、4；3 关注 2、4；4 关注 2（形成 2 的粉丝：3、4）
INSERT INTO blog_follow (id, follower_id, followee_id, create_time) VALUES (7001, 2, 3, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 10 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_follow (id, follower_id, followee_id, create_time) VALUES (7002, 2, 4, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 9 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_follow (id, follower_id, followee_id, create_time) VALUES (7003, 3, 2, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 8 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_follow (id, follower_id, followee_id, create_time) VALUES (7004, 3, 4, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 7 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;
INSERT INTO blog_follow (id, follower_id, followee_id, create_time) VALUES (7005, 4, 2, DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 6 DAY)) ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;