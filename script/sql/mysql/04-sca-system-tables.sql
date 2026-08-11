-- ============================================================
-- 04-sca-system-tables.sql：spring-cloud-system 库业务表 + 种子（docker init 统一管理）
-- 变更（openspec/changes/infra-docker-managed）：建表由服务 Flyway 移入 docker-initdb
-- 内容整合自 system 服务原迁移 V1.0.0（RBAC 四表 + 三角色/菜单种子）与 V1.1.0（监控/操作日志）
-- ============================================================

-- 连接字符集显式 utf8mb4：容器内 mysql 客户端默认连接字符集为 latin1（无 LANG 环境），
-- 缺此声明时本脚本全部中文（DDL 注释 + INSERT 值）会被按 latin1 读再存，产生双重编码乱码
-- （与 02/03/06/07 脚本对齐，修复见 openspec/changes/fix-db-chinese-garbled）
SET NAMES utf8mb4;

USE `spring-cloud-system`;

-- ============================================================
-- spring-cloud-system 库 RBAC 核心建表脚本（V1.0.0 全新初始化）
-- 变更（openspec/changes/adjust-db-schema）：
--   1. 库名=模块名：本脚本运行于 spring-cloud-system 库（system 服务独占）
--   2. 表前缀统一 system_：sys_user→system_user、sys_role→system_role、
--      sys_menu→system_menu、sys_role_menu→system_role_menu
--   3. 删除冗余表：sys_dept/sys_dict/sys_param/sys_notice/sys_user_role/sys_role_dept/sys_oauth2_client
--   4. 用户表单角色：system_user 删 dept_id、加 role_id（逻辑引用 system_role.id，单角色）
--   5. 角色表三角色模型：super_admin(999)/admin(99)/user(10)，删 data_scope、加 permission_level
--   6. 菜单数据入库：menu_type 字符串枚举（DIRECTORY/MENU/BUTTON）+ 按钮级权限点 + 角色-菜单分配
--       （变更 menu-enum-and-home-route：已删除 menu_scope 列与首页公开菜单，个人主页路径前缀 /home/*）
--       （变更 frontend-header-menu-restructure：component 字段由 dashboard/{X} 改为业务域路径，
--         如 home/Profile、article/Write、comment/Manage、system/UserList、stats/Stats、monitor/Monitor）
-- 幂等：INSERT 全部使用 ON DUPLICATE KEY UPDATE；docker init 整脚本单次执行
-- ============================================================

-- ===== 1. system_user 用户表 =====
CREATE TABLE IF NOT EXISTS system_user (
    id              BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    username        VARCHAR(64)  NOT NULL                          COMMENT '登录账号（唯一）',
    password        VARCHAR(128) NOT NULL                          COMMENT '密码（Argon2id 哈希存储，禁止明文/BCrypt/MD5）',
    nickname        VARCHAR(64)  NOT NULL DEFAULT ''               COMMENT '昵称',
    email           VARCHAR(128) NULL                              COMMENT '邮箱',
    phone           VARCHAR(32)  NULL                              COMMENT '手机号（唯一）',
    avatar          VARCHAR(255) NULL                              COMMENT '头像 URL',
    role_id         BIGINT       NULL                              COMMENT '角色 ID（逻辑引用 system_role.id，单角色；不加物理外键，由应用层保证一致性）',
    bio             VARCHAR(512) NULL                              COMMENT '个人简介',
    status          VARCHAR(32)  NOT NULL DEFAULT 'NORMAL'          COMMENT '状态：TO_BE_ACTIVATED=待激活 NORMAL=正常 DISABLE=禁用 LOCK=锁定 DELETED=已删除',
    fail_count      INT          NOT NULL DEFAULT 0                COMMENT '连续登录失败次数',
    lock_until      DATETIME     NULL                              COMMENT '锁定截止时间',
    last_login_time DATETIME     NULL                              COMMENT '最后登录时间',
    last_login_ip   VARCHAR(64)  NULL                              COMMENT '最后登录 IP',
    creator         BIGINT       NULL                              COMMENT '创建人 ID',
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater         BIGINT       NULL                              COMMENT '更新人 ID',
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    version         INT          NOT NULL DEFAULT 0                COMMENT '乐观锁版本号',
    deleted         SMALLINT     NOT NULL DEFAULT 0                COMMENT '逻辑删除：0=未删 1=已删',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    UNIQUE KEY uk_phone (phone),
    KEY idx_system_user_role_id (role_id),
    KEY idx_system_user_status (status),
    KEY idx_system_user_create_time (create_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '用户账号表（全项目地基）';

-- ===== 2. system_role 角色表（三角色等级模型） =====
CREATE TABLE IF NOT EXISTS system_role (
    id               BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    role_code        VARCHAR(64)  NOT NULL                          COMMENT '角色编码（唯一，全小写下划线：super_admin/admin/user）',
    role_name        VARCHAR(64)  NOT NULL                          COMMENT '角色名称（超级管理员/管理员/用户）',
    permission_level INT          NOT NULL                          COMMENT '权限等级：999=超级管理员 99=管理员 10=用户；高等级角色自动包含所有低等级角色的权限',
    sort             INT          NOT NULL DEFAULT 0                COMMENT '排序',
    status           VARCHAR(16)  NOT NULL DEFAULT 'NORMAL'          COMMENT '状态：NORMAL=正常 DISABLE=禁用',
    remark           VARCHAR(255) NULL                              COMMENT '备注',
    creator          BIGINT       NULL                              COMMENT '创建人 ID',
    create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater          BIGINT       NULL                              COMMENT '更新人 ID',
    update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    version          INT          NOT NULL DEFAULT 0                COMMENT '乐观锁版本号',
    deleted          SMALLINT     NOT NULL DEFAULT 0                COMMENT '逻辑删除：0=未删 1=已删',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_code (role_code),
    KEY idx_system_role_level (permission_level)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '角色表（三角色等级模型）';

-- ===== 3. system_menu 菜单表（树形，数据库驱动前端导航） =====
CREATE TABLE IF NOT EXISTS system_menu (
    id          BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    parent_id   BIGINT       NOT NULL DEFAULT 0                COMMENT '父菜单 ID（0=根）',
    menu_name   VARCHAR(64)  NOT NULL                          COMMENT '菜单名称',
    menu_type   VARCHAR(16)  NOT NULL                          COMMENT '类型：DIRECTORY=目录（仅分组不跳转）MENU=菜单（承载跳转）BUTTON=按钮（权限点）',
    path        VARCHAR(255) NULL                              COMMENT '前端路由路径',
    component   VARCHAR(255) NULL                              COMMENT '前端组件路径',
    perms       VARCHAR(128) NULL                              COMMENT '权限标识（按钮级，如 blog:article:create）',
    icon        VARCHAR(64)  NULL                              COMMENT '图标',
    sort        INT          NOT NULL DEFAULT 0                COMMENT '排序',
    visible     VARCHAR(16)  NOT NULL DEFAULT 'SHOW'           COMMENT '可见性：SHOW=可见 HIDE=隐藏',
    status      VARCHAR(16)  NOT NULL DEFAULT 'NORMAL'        COMMENT '状态：NORMAL=正常 DISABLE=禁用',
    creator     BIGINT       NULL                              COMMENT '创建人 ID',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater     BIGINT       NULL                              COMMENT '更新人 ID',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    version     INT          NOT NULL DEFAULT 0                COMMENT '乐观锁版本号',
    deleted     SMALLINT     NOT NULL DEFAULT 0                COMMENT '逻辑删除：0=未删 1=已删',
    PRIMARY KEY (id),
    KEY idx_system_menu_parent_id (parent_id),
    KEY idx_system_menu_perms (perms)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '菜单/权限点表（数据库驱动路由）';

-- ===== 4. system_role_menu 角色-菜单关联表 =====
-- 权限等级继承：查询时按「用户角色 grade ≤ 绑定角色 grade」合并，高等级自动含低等级菜单
CREATE TABLE IF NOT EXISTS system_role_menu (
    role_id     BIGINT   NOT NULL                          COMMENT '角色 ID（system_role.id）',
    menu_id     BIGINT   NOT NULL                          COMMENT '菜单/权限点 ID（system_menu.id）',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (role_id, menu_id),
    KEY idx_system_role_menu_menu_id (menu_id)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '角色-菜单关联表（等级继承）';

-- ===== 5. 初始用户数据 =====
-- admin（id=1）：平台管理员，关联 admin 角色（id=2）；密码 Admin@123 已用 Argon2id(m=16384,t=3,p=2) 加密
INSERT INTO system_user (id, username, password, nickname, email, role_id, status, create_time, update_time, version, deleted)
VALUES (1, 'admin', '$argon2id$v=19$m=16384,t=3,p=2$DiiuHn4EwitHMUJ/h53PJg$dJTa44VvioZo/X4ySR8zcexBsakTVmv00LQU63dG+Po', '超级管理员', 'admin@example.com', 2, 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- root（id=9001）：超级管理员，关联 super_admin 角色（id=1）；密码 Abcd1234 的 Argon2id 哈希
INSERT INTO system_user (id, username, password, nickname, email, role_id, status, create_time, update_time, version, deleted)
VALUES (9001, 'root', '$argon2id$v=19$m=16384,t=3,p=2$/FnTus0xnZ8bZIk0MaR6jg$LfHSlokuTLd0Ncm6lQxHHCIf2OuNi484ai6h+hncuww', '超级管理员', 'root@example.com', 1, 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 6. 三角色种子数据 =====
-- 等级继承：super_admin(999) ⊇ admin(99) ⊇ user(10)
INSERT INTO system_role (id, role_code, role_name, permission_level, sort, status, remark, create_time, update_time, version, deleted)
VALUES (1, 'super_admin', '超级管理员', 999, 0, 'NORMAL', '平台超管，拥有全部权限', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

INSERT INTO system_role (id, role_code, role_name, permission_level, sort, status, remark, create_time, update_time, version, deleted)
VALUES (2, 'admin', '管理员', 99, 1, 'NORMAL', '内容审核与用户管理', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

INSERT INTO system_role (id, role_code, role_name, permission_level, sort, status, remark, create_time, update_time, version, deleted)
VALUES (3, 'user', '用户', 10, 2, 'NORMAL', '普通用户（含作者能力，由权限点授予）', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 7. 菜单数据：个人主页分组目录（menu_type='DIRECTORY' 目录作为分组） =====
INSERT INTO system_menu (id, parent_id, menu_name, menu_type, path, component, perms, icon, sort, visible, status, create_time, update_time, version, deleted) VALUES
(2001, 0, '基础', 'DIRECTORY', NULL, NULL, NULL, NULL, 1, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2002, 0, '内容管理', 'DIRECTORY', NULL, NULL, NULL, NULL, 2, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2003, 0, '系统管理', 'DIRECTORY', NULL, NULL, NULL, NULL, 3, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2004, 0, '运维', 'DIRECTORY', NULL, NULL, NULL, NULL, 4, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 8. 菜单数据：个人主页菜单叶子（menu_type='MENU'，component 为前端视图路径） =====
INSERT INTO system_menu (id, parent_id, menu_name, menu_type, path, component, perms, icon, sort, visible, status, create_time, update_time, version, deleted) VALUES
-- 基础分组（2001）
(2101, 2001, '个人资料', 'MENU', '/home/profile', 'home/Profile', NULL, 'person', 1, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2102, 2001, '修改密码', 'MENU', '/home/password', 'home/Password', NULL, 'lock', 2, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
-- 内容管理分组（2002）
(2103, 2002, '我的文章', 'MENU', '/home/articles', 'article/MyArticles', NULL, 'document', 1, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2104, 2002, '草稿箱', 'MENU', '/home/drafts', 'article/Drafts', NULL, 'create', 2, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2105, 2002, '撰写文章', 'MENU', '/home/write', 'article/Write', NULL, 'edit', 3, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2107, 2002, '我的收藏', 'MENU', '/home/favorites', 'home/Favorites', NULL, 'star', 4, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2108, 2002, '我的点赞', 'MENU', '/home/likes', 'home/Likes', NULL, 'thumbs-up', 5, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2109, 2002, '我的评论', 'MENU', '/home/comments', 'comment/MyComments', NULL, 'chatbubble', 6, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2110, 2002, '我的关注', 'MENU', '/home/follows', 'home/Follows', NULL, 'people', 7, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2112, 2002, '浏览历史', 'MENU', '/home/history', 'home/History', NULL, 'time', 8, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
-- 系统管理分组（2003）
(2113, 2003, '用户管理', 'MENU', '/home/admin/users', 'system/UserList', NULL, 'user-manage', 1, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
-- 文章不再需要管理页（移除审核，文章直接发布）；评论管理保留并由"审核"改为"处置"（删除不当评论）
(2115, 2003, '评论管理', 'MENU', '/home/admin/comments', 'comment/Manage', NULL, 'comment-audit', 2, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
-- 运维分组（2004）
(2116, 2004, '数据统计', 'MENU', '/home/stats', 'stats/Stats', NULL, 'stats', 1, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2117, 2004, '服务器监控', 'MENU', '/home/monitor', 'monitor/Monitor', NULL, 'monitor', 2, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(2118, 2004, '操作日志', 'MENU', '/home/operation-logs', 'monitor/OperationLog', NULL, 'document-text', 3, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 9. 按钮级权限点（menu_type='BUTTON'，perms 供 StpInterface 权限校验） =====
INSERT INTO system_menu (id, parent_id, menu_name, menu_type, path, component, perms, icon, sort, visible, status, create_time, update_time, version, deleted) VALUES
(3001, 0, '阅读文章', 'BUTTON', NULL, NULL, 'blog:article:read', NULL, 1, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3002, 0, '发表评论', 'BUTTON', NULL, NULL, 'blog:comment:create', NULL, 2, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3003, 0, '发布文章', 'BUTTON', NULL, NULL, 'blog:article:create', NULL, 3, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3004, 0, '编辑自己的文章', 'BUTTON', NULL, NULL, 'blog:article:update:own', NULL, 4, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3005, 0, '删除自己的文章', 'BUTTON', NULL, NULL, 'blog:article:delete:own', NULL, 5, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0),
(3008, 0, '用户管理权限', 'BUTTON', NULL, NULL, 'system:user:manage', NULL, 6, 'SHOW', 'NORMAL', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0, 0)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 9.1 已废弃菜单清理（移除审核能力：文章管理页 + 审核按钮；评论管理页组件改名） =====
-- 新环境本无这些行，DELETE 天然幂等；已初始化环境重放本脚本时据此清理旧菜单与角色-菜单关联，保证前后端一致
DELETE FROM system_menu WHERE id IN (2114, 3006, 3007);
DELETE FROM system_role_menu WHERE menu_id IN (2114, 3006, 3007);
UPDATE system_menu SET component = 'comment/Manage' WHERE id = 2115;

-- ===== 9.2 菜单组件路径迁移（dashboard/* → 业务域路径，幂等） =====
-- 背景：变更 frontend-header-menu-restructure 已将前端 views/dashboard/* 迁移为业务域目录
--      （home/article/comment/system/stats/monitor），菜单 INSERT 的 component 字段已是新值；
--      但已初始化环境重放本脚本时，INSERT 仅 ON DUPLICATE KEY UPDATE update_time，component 不会更新，
--      故此处显式 UPDATE 同步旧值，保证重放后前后端组件路径一致
--      （修复：动态路由组件找不到 dashboard/* 视图而全部回退到个人资料页）。
-- 注：2115 已在 9.1 更新为 comment/Manage，此处不重复。
UPDATE system_menu SET component = 'home/Profile'       WHERE id = 2101;
UPDATE system_menu SET component = 'home/Password'      WHERE id = 2102;
UPDATE system_menu SET component = 'article/MyArticles' WHERE id = 2103;
UPDATE system_menu SET component = 'article/Drafts'     WHERE id = 2104;
UPDATE system_menu SET component = 'article/Write'      WHERE id = 2105;
UPDATE system_menu SET component = 'home/Favorites'     WHERE id = 2107;
UPDATE system_menu SET component = 'home/Likes'         WHERE id = 2108;
UPDATE system_menu SET component = 'comment/MyComments' WHERE id = 2109;
UPDATE system_menu SET component = 'home/Follows'       WHERE id = 2110;
UPDATE system_menu SET component = 'home/History'       WHERE id = 2112;
UPDATE system_menu SET component = 'system/UserList'    WHERE id = 2113;
UPDATE system_menu SET component = 'stats/Stats'        WHERE id = 2116;
UPDATE system_menu SET component = 'monitor/Monitor'    WHERE id = 2117;

-- ===== 11. 角色-菜单分配（system_role_menu） =====
-- 等级继承：查询时按「用户角色等级 ≤ 绑定角色等级」合并，故 admin(99) 自动含 user(10) 菜单，super_admin(999) 全量
-- super_admin(1)：全部主页目录 + 叶子（2001-2004, 2101-2118）；权限走通配符，不分配按钮
INSERT INTO system_role_menu (role_id, menu_id, create_time) VALUES
(1, 2001, CURRENT_TIMESTAMP), (1, 2002, CURRENT_TIMESTAMP), (1, 2003, CURRENT_TIMESTAMP), (1, 2004, CURRENT_TIMESTAMP),
(1, 2101, CURRENT_TIMESTAMP), (1, 2102, CURRENT_TIMESTAMP), (1, 2103, CURRENT_TIMESTAMP), (1, 2104, CURRENT_TIMESTAMP),
(1, 2105, CURRENT_TIMESTAMP), (1, 2107, CURRENT_TIMESTAMP), (1, 2108, CURRENT_TIMESTAMP),
(1, 2109, CURRENT_TIMESTAMP), (1, 2110, CURRENT_TIMESTAMP), (1, 2112, CURRENT_TIMESTAMP),
(1, 2113, CURRENT_TIMESTAMP), (1, 2115, CURRENT_TIMESTAMP), (1, 2116, CURRENT_TIMESTAMP),
(1, 2117, CURRENT_TIMESTAMP), (1, 2118, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- admin(2)：全部主页目录 + 叶子 + 按钮（2001-2004, 2101-2118 除 2106/2111, 3001-3008）
INSERT INTO system_role_menu (role_id, menu_id, create_time) VALUES
(2, 2001, CURRENT_TIMESTAMP), (2, 2002, CURRENT_TIMESTAMP), (2, 2003, CURRENT_TIMESTAMP), (2, 2004, CURRENT_TIMESTAMP),
(2, 2101, CURRENT_TIMESTAMP), (2, 2102, CURRENT_TIMESTAMP), (2, 2103, CURRENT_TIMESTAMP), (2, 2104, CURRENT_TIMESTAMP),
(2, 2105, CURRENT_TIMESTAMP), (2, 2107, CURRENT_TIMESTAMP), (2, 2108, CURRENT_TIMESTAMP),
(2, 2109, CURRENT_TIMESTAMP), (2, 2110, CURRENT_TIMESTAMP), (2, 2112, CURRENT_TIMESTAMP),
(2, 2113, CURRENT_TIMESTAMP), (2, 2115, CURRENT_TIMESTAMP), (2, 2116, CURRENT_TIMESTAMP),
(2, 2117, CURRENT_TIMESTAMP), (2, 2118, CURRENT_TIMESTAMP),
(2, 3001, CURRENT_TIMESTAMP), (2, 3002, CURRENT_TIMESTAMP), (2, 3003, CURRENT_TIMESTAMP), (2, 3004, CURRENT_TIMESTAMP),
(2, 3005, CURRENT_TIMESTAMP), (2, 3008, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- user(3)：基础 + 内容管理 + 作者能力按钮（2001, 2002, 2101-2112 除 2106/2111, 3001-3005）
-- 原 AUTHOR 角色的菜单绑定（含发文/编辑/删除自己文章）迁移至 user 角色
INSERT INTO system_role_menu (role_id, menu_id, create_time) VALUES
(3, 2001, CURRENT_TIMESTAMP), (3, 2002, CURRENT_TIMESTAMP),
(3, 2101, CURRENT_TIMESTAMP), (3, 2102, CURRENT_TIMESTAMP), (3, 2103, CURRENT_TIMESTAMP), (3, 2104, CURRENT_TIMESTAMP),
(3, 2105, CURRENT_TIMESTAMP), (3, 2107, CURRENT_TIMESTAMP), (3, 2108, CURRENT_TIMESTAMP),
(3, 2109, CURRENT_TIMESTAMP), (3, 2110, CURRENT_TIMESTAMP), (3, 2112, CURRENT_TIMESTAMP),
(3, 3001, CURRENT_TIMESTAMP), (3, 3002, CURRENT_TIMESTAMP), (3, 3003, CURRENT_TIMESTAMP), (3, 3004, CURRENT_TIMESTAMP),
(3, 3005, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE create_time = CURRENT_TIMESTAMP;

-- ============================================================
-- 说明：
-- 1. 菜单模型（变更 menu-enum-and-home-route）：
--    - menu_type 为字符串枚举：DIRECTORY=目录（仅分组不跳转）/ MENU=菜单（承载跳转）/ BUTTON=按钮（权限点）；
--    - 已删除 menu_scope 列与首页公开菜单（1001-1005），菜单仅归属个人主页（按用户角色等级过滤，经 GET /api/system/menus/my 返回）；
--    - 个人主页路径前缀统一 /home/*（原 /dashboard/*）。
-- 2. 已有库手工迁移 SQL（本脚本 CREATE TABLE IF NOT EXISTS 对旧库不生效，需手动执行）：
--    ALTER TABLE system_menu MODIFY menu_type VARCHAR(16) NOT NULL COMMENT '类型：DIRECTORY=目录 MENU=菜单 BUTTON=按钮';
--    UPDATE system_menu SET menu_type = CASE menu_type WHEN '1' THEN 'DIRECTORY' WHEN '2' THEN 'MENU' WHEN '3' THEN 'BUTTON' ELSE menu_type END;
--    ALTER TABLE system_menu DROP COLUMN menu_scope;
--    DELETE FROM system_menu WHERE id IN (1001, 1003, 1004, 1005);
--    UPDATE system_menu SET path = CONCAT('/home', SUBSTRING(path, LENGTH('/dashboard') + 1)) WHERE path LIKE '/dashboard/%';
-- 3. 状态字段枚举化迁移 SQL（变更 enum-typed-status-fields，已初始化环境重放后需手动执行数字码→字符码转换）：
--    ALTER TABLE system_user MODIFY status VARCHAR(32) NOT NULL DEFAULT 'NORMAL' COMMENT '状态：TO_BE_ACTIVATED=待激活 NORMAL=正常 DISABLE=禁用 LOCK=锁定 DELETED=已删除';
--    UPDATE system_user SET status = CASE status WHEN '1' THEN 'TO_BE_ACTIVATED' WHEN '2' THEN 'NORMAL' WHEN '3' THEN 'DISABLE' WHEN '4' THEN 'LOCK' WHEN '5' THEN 'DELETED' END;
--    ALTER TABLE system_role MODIFY status VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT '状态：NORMAL=正常 DISABLE=禁用';
--    UPDATE system_role SET status = CASE status WHEN '1' THEN 'NORMAL' WHEN '2' THEN 'DISABLE' END;
--    ALTER TABLE system_menu MODIFY visible VARCHAR(16) NOT NULL DEFAULT 'SHOW' COMMENT '可见性：SHOW=可见 HIDE=隐藏';
--    ALTER TABLE system_menu MODIFY status VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT '状态：NORMAL=正常 DISABLE=禁用';
--    UPDATE system_menu SET visible = CASE visible WHEN '1' THEN 'SHOW' WHEN '0' THEN 'HIDE' END;
--    UPDATE system_menu SET status = CASE status WHEN '1' THEN 'NORMAL' WHEN '2' THEN 'DISABLE' END;
--    ALTER TABLE system_monitor_alert MODIFY status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE=告警中 RECOVERED=已恢复';
--    UPDATE system_monitor_alert SET status = CASE status WHEN '1' THEN 'ACTIVE' WHEN '2' THEN 'RECOVERED' END;
--    （注意：以上 UPDATE 需在对应 ALTER 之后执行，且先于新代码发布，避免旧代码读写字符码失败）
-- 4. 新增表 system_monitor_* 与 system_operation_log_* 见 V1.1.0__monitor_and_operation_log_tables.sql。
-- 5. blog 侧表（blog_article/blog_follow/blog_message 等）由 blog 服务迁移脚本创建，见其 db/migration。
-- ============================================================
-- ============================================================
-- spring-cloud-system 库监控 + 操作日志归档表（V1.1.0）
-- 变更（openspec/changes/adjust-db-schema）：表前缀统一 system_
--   monitor_metric→system_monitor_metric、monitor_alert_rule→system_monitor_alert_rule、
--   monitor_alert→system_monitor_alert、biz_operation_log_202608→system_operation_log_202608
-- 说明：本脚本运行于 spring-cloud-system 库；旧 t_follow/t_message 已迁至 blog 服务（spring-cloud-blog 库）
-- ============================================================

-- ===== 1. system_monitor_metric 指标时序表 =====
-- 采集来源：system 服务 OSHI 主机指标 + Nacos 发现各服务 /actuator/prometheus 应用指标；每 10s 采样，保留 7 天
CREATE TABLE IF NOT EXISTS system_monitor_metric (
    id           BIGINT         NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    node_type    VARCHAR(16)    NOT NULL                          COMMENT '节点类型：host=主机 app=微服务实例',
    node_key     VARCHAR(64)    NOT NULL                          COMMENT '节点标识（host=本机；app={服务名}:{ip}:{port}）',
    metric_key   VARCHAR(64)    NOT NULL                          COMMENT '指标名：cpu_usage/memory_usage/disk_usage/network_in/network_out/thread_count/jvm_heap_used_bytes/jvm_gc_count/http_requests_total',
    metric_value DECIMAL(12,2)  NOT NULL                          COMMENT '指标值（字节类指标存原始数值，前端按需换算）',
    sample_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '采样时间',
    create_time  DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '写入时间',
    PRIMARY KEY (id),
    KEY idx_metric_node_key_time (node_key, metric_key, sample_time),
    KEY idx_metric_key_time (metric_key, sample_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '监控指标时序表（主机+应用采样）';

-- ===== 2. system_monitor_alert_rule 告警规则表 =====
-- 阈值规则：采样后按 (metric_key, operator, threshold) 比对，命中产生告警
CREATE TABLE IF NOT EXISTS system_monitor_alert_rule (
    id           BIGINT        NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    rule_name    VARCHAR(64)   NOT NULL                          COMMENT '规则名称（如 CPU 使用率过高）',
    metric_key   VARCHAR(64)   NOT NULL                          COMMENT '监控指标名（与 system_monitor_metric.metric_key 对齐）',
    operator     VARCHAR(8)    NOT NULL DEFAULT '>'             COMMENT '比较操作符：> >= < <=',
    threshold    DECIMAL(12,2) NOT NULL                          COMMENT '阈值（如 90 表示 90%）',
    level        SMALLINT      NOT NULL DEFAULT 1                COMMENT '告警级别：1=警告 2=严重',
    enabled      SMALLINT      NOT NULL DEFAULT 1                COMMENT '规则开关：1=启用 0=禁用',
    remark       VARCHAR(255)  NULL                              COMMENT '备注',
    creator      BIGINT        NULL                              COMMENT '创建人 ID',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updater      BIGINT        NULL                              COMMENT '更新人 ID',
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_alert_rule_metric (metric_key)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '监控告警规则表';

-- ===== 3. system_monitor_alert 告警记录表 =====
-- 超阈值写入（status=1 active）；指标回落改 status=2 recovered
CREATE TABLE IF NOT EXISTS system_monitor_alert (
    id           BIGINT        NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    rule_id      BIGINT        NOT NULL                          COMMENT '触发规则的 ID（system_monitor_alert_rule.id）',
    rule_name    VARCHAR(64)   NOT NULL                          COMMENT '规则名称（冗余快照，规则删除后仍可读）',
    metric_key   VARCHAR(64)   NOT NULL                          COMMENT '指标名',
    node_key     VARCHAR(64)   NOT NULL                          COMMENT '触发节点标识',
    metric_value DECIMAL(12,2) NOT NULL                          COMMENT '触发时的指标值',
    threshold    DECIMAL(12,2) NOT NULL                          COMMENT '规则的阈值',
    level        SMALLINT      NOT NULL DEFAULT 1                COMMENT '告警级别：1=警告 2=严重',
    status       VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE'         COMMENT '状态：ACTIVE=告警中(active) RECOVERED=已恢复(recovered)',
    alert_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '告警触发时间',
    recover_time DATETIME      NULL                              COMMENT '恢复时间（未恢复为 NULL）',
    create_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_alert_status_time (status, alert_time),
    KEY idx_alert_metric (metric_key)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '监控告警记录表';

-- ===== 4. 默认告警规则种子 =====
-- CPU 使用率 > 90%（严重级）、内存使用率 > 85%（警告级）；固定 ID 便于升级补充规则，幂等
INSERT INTO system_monitor_alert_rule (id, rule_name, metric_key, operator, threshold, level, enabled, remark, creator, create_time, update_time)
VALUES (1, 'CPU 使用率过高', 'cpu_usage', '>', 90, 2, 1, '主机 CPU 使用率超过 90% 触发严重告警', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

INSERT INTO system_monitor_alert_rule (id, rule_name, metric_key, operator, threshold, level, enabled, remark, creator, create_time, update_time)
VALUES (2, '内存使用率过高', 'memory_usage', '>', 85, 1, 1, '主机内存使用率超过 85% 触发警告', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
ON DUPLICATE KEY UPDATE update_time = CURRENT_TIMESTAMP;

-- ===== 5. system_operation_log_202608 操作日志冷表（按月分表模板） =====
-- 由 XXL-JOB OperationLogArchiveJob 将 MongoDB operation_log 旧数据按月归档
-- 本迁移仅建当月表（202608）作为模板；后续月份由任务动态 CREATE TABLE IF NOT EXISTS system_operation_log_YYYYMM
-- 字段对齐 com.xytang.common.mongo.document.OperationLogDoc，另加 mongo_id 唯一键保证幂等
CREATE TABLE IF NOT EXISTS system_operation_log_202608 (
    id             BIGINT       NOT NULL                          COMMENT '主键 ID（雪花 ID）',
    mongo_id       VARCHAR(64)  NOT NULL                          COMMENT 'MongoDB 源文档 _id（幂等唯一键）',
    trace_id       VARCHAR(64)  NULL                              COMMENT '链路追踪 ID（X-Trace-Id）',
    user_id        BIGINT       NULL                              COMMENT '操作人 ID（X-Login-Id）',
    username       VARCHAR(64)  NULL                              COMMENT '操作人用户名',
    module         VARCHAR(64)  NULL                              COMMENT '所属模块（如 system/user）',
    action         VARCHAR(64)  NULL                              COMMENT '动作描述（如 新增/删除）',
    request_method VARCHAR(16)  NULL                              COMMENT 'HTTP 方法（GET/POST/...）',
    request_uri    VARCHAR(255) NULL                              COMMENT '请求 URI',
    params         TEXT         NULL                              COMMENT '参数摘要（敏感字段已脱敏 JSON）',
    result_msg     VARCHAR(500) NULL                              COMMENT '结果消息（成功/失败摘要）',
    cost_ms        BIGINT       NULL                              COMMENT '耗时（毫秒）',
    ip             VARCHAR(64)  NULL                              COMMENT '来源 IP',
    create_time    DATETIME     NOT NULL                          COMMENT '操作时间（归档依据）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_system_op_log_mongo_id (mongo_id),
    KEY idx_system_op_log_create_time (create_time)
) DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci COMMENT '操作日志冷表（按月，202608 模板）';