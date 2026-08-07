-- ============================================================
-- PostgreSQL 评论库初始化：仅建 sca_comment 库
-- 挂载位置：script/sql/postgres/ → PostgreSQL 容器 docker-entrypoint-initdb.d（01 号）
-- 说明：t_comment / t_comment_like 改由 comment 服务启动时 Flyway 自动建表
--       （源：spring-cloud-comment/src/main/resources/db/migration/V1.0.0__init_comment_tables.sql）
-- ============================================================

-- 创建独立评论库（docker-entrypoint-initdb.d 首个脚本执行时默认库为 POSTGRES_DB）
CREATE DATABASE sca_comment ENCODING 'UTF8';