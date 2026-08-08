-- ============================================================
-- V1.3.0 RBAC 菜单数据初始化
-- 变更背景（openspec/changes/super-admin-and-db-driven-menu）：
--   1. 超级管理员从 Nacos 配置迁移为数据库用户 root（id=9001，关联 super_admin 角色）
--   2. 菜单数据入库：sys_menu 新增 menu_scope 字段区分「首页公开菜单(1)」与「个人主页菜单(2)」
--   3. 角色-菜单分配入 sys_role_menu，前端菜单/动态路由由数据库驱动
--   4. 按钮级权限点（menu_type=3 的 perms）入库，替代原「角色→权限常量映射」
-- 幂等保证：INSERT 全部使用 ON DUPLICATE KEY UPDATE；ALTER 由 Flyway 保证单次执行
-- ============================================================

-- ===== 1. sys_menu 表新增 menu_scope 列（菜单作用域） =====
ALTER TABLE sys_menu ADD COLUMN menu_scope SMALLINT NOT NULL DEFAULT 2 COMMENT '菜单作用域：1=首页公开（游客可见） 2=个人主页（登录后按角色可见）' AFTER component;

-- ===== 2. 超管 root 入库（密码 Abcd1234 的 Argon2id 哈希，与后端 PasswordEncoder 参数一致） =====
INSERT INTO sys_user (id, username, password, nickname, email, status, create_time, update_time, version, deleted)
VALUES (9001, 'root', '$argon2id$v=19$m=16384,t=3,p=2$/FnTus0xnZ8bZIk0MaR6jg$LfHSlokuTLd0Ncm6lQxHHCIf2OuNi484ai6h+hncuww', '超级管理员', 'root@example.com', 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- root 关联 super_admin 角色（id=1，V1.0.0 已建）
INSERT INTO sys_user_role (user_id, role_id, create_time) VALUES (9001, 1, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- ===== 3. admin 降级为普通管理员：解除 super_admin，关联 ADMIN 角色 =====
-- 先插入 ADMIN 角色（id=4，与 seed.sql 一致，幂等）
INSERT INTO sys_role (id, role_code, role_name, data_scope, sort, status, create_time, update_time, version, deleted)
VALUES (4, 'ADMIN', '管理员', 1, 0, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- 解除 admin(id=1) 的 super_admin(id=1) 关联（V1.0.0 初始化写入）
DELETE FROM sys_user_role WHERE user_id = 1 AND role_id = 1;

-- admin 关联 ADMIN 角色（id=4）
INSERT INTO sys_user_role (user_id, role_id, create_time) VALUES (1, 4, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- ===== 4. 菜单数据：首页公开菜单（menu_scope=1，menu_type=2 平铺） =====
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, path, component, perms, icon, sort, visible, status, menu_scope, create_time, update_time, version, deleted) VALUES
(1001, 0, '首页', 2, '/', NULL, NULL, 'home', 1, 1, 2, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(1002, 0, '订阅', 2, '/subscriptions', NULL, NULL, 'subscriptions', 2, 1, 2, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(1003, 0, '关注', 2, '/follows', NULL, NULL, 'follows', 3, 1, 2, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(1004, 0, '收藏', 2, '/favorites', NULL, NULL, 'favorites', 4, 1, 2, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(1005, 0, '历史', 2, '/history', NULL, NULL, 'history', 5, 1, 2, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 5. 菜单数据：个人主页分组目录（menu_scope=2，menu_type=1 目录作为分组） =====
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, path, component, perms, icon, sort, visible, status, menu_scope, create_time, update_time, version, deleted) VALUES
(2001, 0, '基础', 1, NULL, NULL, NULL, NULL, 1, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2002, 0, '内容管理', 1, NULL, NULL, NULL, NULL, 2, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2003, 0, '系统管理', 1, NULL, NULL, NULL, NULL, 3, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2004, 0, '运维', 1, NULL, NULL, NULL, NULL, 4, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 6. 菜单数据：个人主页菜单叶子（menu_scope=2，menu_type=2，component 为前端视图路径） =====
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, path, component, perms, icon, sort, visible, status, menu_scope, create_time, update_time, version, deleted) VALUES
-- 基础分组（2001）
(2101, 2001, '个人资料', 2, '/dashboard/profile', 'dashboard/Profile', NULL, 'person', 1, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2102, 2001, '修改密码', 2, '/dashboard/password', 'dashboard/Password', NULL, 'lock', 2, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
-- 内容管理分组（2002）
(2103, 2002, '我的文章', 2, '/dashboard/articles', 'dashboard/MyArticles', NULL, 'document', 1, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2104, 2002, '草稿箱', 2, '/dashboard/drafts', 'dashboard/Drafts', NULL, 'create', 2, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2105, 2002, '撰写文章', 2, '/dashboard/write', 'dashboard/Write', NULL, 'edit', 3, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2106, 2002, '专栏管理', 2, '/dashboard/columns', 'dashboard/Columns', NULL, 'grid', 4, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2107, 2002, '我的收藏', 2, '/dashboard/favorites', 'dashboard/Favorites', NULL, 'star', 5, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2108, 2002, '我的点赞', 2, '/dashboard/likes', 'dashboard/Likes', NULL, 'thumbs-up', 6, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2109, 2002, '我的评论', 2, '/dashboard/comments', 'dashboard/MyComments', NULL, 'chatbubble', 7, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2110, 2002, '我的关注', 2, '/dashboard/follows', 'dashboard/Follows', NULL, 'people', 8, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2111, 2002, '我的订阅', 2, '/dashboard/subscriptions', 'dashboard/Subscriptions', NULL, 'albums', 9, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2112, 2002, '浏览历史', 2, '/dashboard/history', 'dashboard/BrowseHistory', NULL, 'time', 10, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
-- 系统管理分组（2003）
(2113, 2003, '用户管理', 2, '/dashboard/admin/users', 'dashboard/UserList', NULL, 'user-manage', 1, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2114, 2003, '文章管理', 2, '/dashboard/admin/articles', 'dashboard/ArticleAudit', NULL, 'audit', 2, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2115, 2003, '评论管理', 2, '/dashboard/admin/comments', 'dashboard/CommentAudit', NULL, 'comment-audit', 3, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
-- 运维分组（2004）
(2116, 2004, '数据统计', 2, '/dashboard/stats', 'dashboard/Stats', NULL, 'stats', 1, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2117, 2004, '服务器监控', 2, '/dashboard/monitor', 'dashboard/Monitor', NULL, 'monitor', 2, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 7. 按钮级权限点（menu_type=3，perms 供 StpInterface 权限校验，替代原角色→常量映射） =====
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, path, component, perms, icon, sort, visible, status, menu_scope, create_time, update_time, version, deleted) VALUES
(3001, 0, '阅读文章', 3, NULL, NULL, 'blog:article:read', NULL, 1, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3002, 0, '发表评论', 3, NULL, NULL, 'blog:comment:create', NULL, 2, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3003, 0, '发布文章', 3, NULL, NULL, 'blog:article:create', NULL, 3, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3004, 0, '编辑自己的文章', 3, NULL, NULL, 'blog:article:update:own', NULL, 4, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3005, 0, '删除自己的文章', 3, NULL, NULL, 'blog:article:delete:own', NULL, 5, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3006, 0, '审核文章', 3, NULL, NULL, 'blog:article:audit', NULL, 6, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3007, 0, '审核评论', 3, NULL, NULL, 'blog:comment:audit', NULL, 7, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3008, 0, '用户管理权限', 3, NULL, NULL, 'system:user:manage', NULL, 8, 1, 2, 2, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 8. 角色-菜单分配（sys_role_menu） =====
-- 角色：1=super_admin（全部主页目录+叶子，权限走通配符故不分配按钮）、4=ADMIN（全部含按钮）、
--       2=USER（基础+内容管理+USER 按钮）、3=AUTHOR（基础+内容管理+AUTHOR 按钮）
-- 首页公开菜单（menu_scope=1）不参与角色分配，由公开接口直接查询

-- super_admin(1)：全部主页目录 + 叶子（2001-2004, 2101-2117）
INSERT INTO sys_role_menu (role_id, menu_id, create_time) VALUES
(1, 2001, CURRENT_TIMESTAMP), (1, 2002, CURRENT_TIMESTAMP), (1, 2003, CURRENT_TIMESTAMP), (1, 2004, CURRENT_TIMESTAMP),
(1, 2101, CURRENT_TIMESTAMP), (1, 2102, CURRENT_TIMESTAMP), (1, 2103, CURRENT_TIMESTAMP), (1, 2104, CURRENT_TIMESTAMP),
(1, 2105, CURRENT_TIMESTAMP), (1, 2106, CURRENT_TIMESTAMP), (1, 2107, CURRENT_TIMESTAMP), (1, 2108, CURRENT_TIMESTAMP),
(1, 2109, CURRENT_TIMESTAMP), (1, 2110, CURRENT_TIMESTAMP), (1, 2111, CURRENT_TIMESTAMP), (1, 2112, CURRENT_TIMESTAMP),
(1, 2113, CURRENT_TIMESTAMP), (1, 2114, CURRENT_TIMESTAMP), (1, 2115, CURRENT_TIMESTAMP), (1, 2116, CURRENT_TIMESTAMP),
(1, 2117, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- ADMIN(4)：全部主页目录 + 叶子 + 按钮（2001-2004, 2101-2117, 3001-3008）
INSERT INTO sys_role_menu (role_id, menu_id, create_time) VALUES
(4, 2001, CURRENT_TIMESTAMP), (4, 2002, CURRENT_TIMESTAMP), (4, 2003, CURRENT_TIMESTAMP), (4, 2004, CURRENT_TIMESTAMP),
(4, 2101, CURRENT_TIMESTAMP), (4, 2102, CURRENT_TIMESTAMP), (4, 2103, CURRENT_TIMESTAMP), (4, 2104, CURRENT_TIMESTAMP),
(4, 2105, CURRENT_TIMESTAMP), (4, 2106, CURRENT_TIMESTAMP), (4, 2107, CURRENT_TIMESTAMP), (4, 2108, CURRENT_TIMESTAMP),
(4, 2109, CURRENT_TIMESTAMP), (4, 2110, CURRENT_TIMESTAMP), (4, 2111, CURRENT_TIMESTAMP), (4, 2112, CURRENT_TIMESTAMP),
(4, 2113, CURRENT_TIMESTAMP), (4, 2114, CURRENT_TIMESTAMP), (4, 2115, CURRENT_TIMESTAMP), (4, 2116, CURRENT_TIMESTAMP),
(4, 2117, CURRENT_TIMESTAMP),
(4, 3001, CURRENT_TIMESTAMP), (4, 3002, CURRENT_TIMESTAMP), (4, 3003, CURRENT_TIMESTAMP), (4, 3004, CURRENT_TIMESTAMP),
(4, 3005, CURRENT_TIMESTAMP), (4, 3006, CURRENT_TIMESTAMP), (4, 3007, CURRENT_TIMESTAMP), (4, 3008, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- USER(2)：基础 + 内容管理 + USER 按钮（2001, 2002, 2101-2112, 3001, 3002）
INSERT INTO sys_role_menu (role_id, menu_id, create_time) VALUES
(2, 2001, CURRENT_TIMESTAMP), (2, 2002, CURRENT_TIMESTAMP),
(2, 2101, CURRENT_TIMESTAMP), (2, 2102, CURRENT_TIMESTAMP), (2, 2103, CURRENT_TIMESTAMP), (2, 2104, CURRENT_TIMESTAMP),
(2, 2105, CURRENT_TIMESTAMP), (2, 2106, CURRENT_TIMESTAMP), (2, 2107, CURRENT_TIMESTAMP), (2, 2108, CURRENT_TIMESTAMP),
(2, 2109, CURRENT_TIMESTAMP), (2, 2110, CURRENT_TIMESTAMP), (2, 2111, CURRENT_TIMESTAMP), (2, 2112, CURRENT_TIMESTAMP),
(2, 3001, CURRENT_TIMESTAMP), (2, 3002, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- AUTHOR(3)：基础 + 内容管理 + AUTHOR 按钮（2001, 2002, 2101-2112, 3001-3005）
INSERT INTO sys_role_menu (role_id, menu_id, create_time) VALUES
(3, 2001, CURRENT_TIMESTAMP), (3, 2002, CURRENT_TIMESTAMP),
(3, 2101, CURRENT_TIMESTAMP), (3, 2102, CURRENT_TIMESTAMP), (3, 2103, CURRENT_TIMESTAMP), (3, 2104, CURRENT_TIMESTAMP),
(3, 2105, CURRENT_TIMESTAMP), (3, 2106, CURRENT_TIMESTAMP), (3, 2107, CURRENT_TIMESTAMP), (3, 2108, CURRENT_TIMESTAMP),
(3, 2109, CURRENT_TIMESTAMP), (3, 2110, CURRENT_TIMESTAMP), (3, 2111, CURRENT_TIMESTAMP), (3, 2112, CURRENT_TIMESTAMP),
(3, 3001, CURRENT_TIMESTAMP), (3, 3002, CURRENT_TIMESTAMP), (3, 3003, CURRENT_TIMESTAMP), (3, 3004, CURRENT_TIMESTAMP),
(3, 3005, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- ============================================================
-- 说明：公开菜单（menu_scope=1）不写入 sys_role_menu，游客通过
-- GET /api/system/menus/public 直接查询；个人主页菜单经
-- GET /api/system/menus/my 按用户角色过滤返回。
-- ============================================================