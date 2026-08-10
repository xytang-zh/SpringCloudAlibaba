## Purpose

保障 sca-fullstack-lab 全部数据源（MySQL/PostgreSQL/MongoDB/Nacos）在容器初始化与运行时写入中文内容时不产生 UTF-8→Latin-1 双重编码乱码，并可在清卷重建后保持中文完整。

## ADDED Requirements

### Requirement: initdb 脚本必须显式声明连接字符集
所有含中文的 MySQL docker-initdb 脚本（`02-nacos-schema.sql` 至 `07-sca-seed.sql`）MUST 在文件开头执行 `SET NAMES utf8mb4;`，确保即使 docker-entrypoint 以 latin1 连接执行也能正确写入中文。PostgreSQL 初始化脚本 MUST 设置 `SET client_encoding TO 'UTF8';` 兜底。

#### Scenario: 脚本被 docker-entrypoint 以 latin1 连接执行
- **WHEN** MySQL 容器首次启动，docker-process-sql 以默认 latin1 连接逐个执行 initdb SQL 脚本
- **THEN** 每个含中文的脚本经 `SET NAMES utf8mb4;` 将连接字符集切换为 utf8mb4，DDL 注释与 INSERT 中文值均以正确编码写入

#### Scenario: 手动重放脚本
- **WHEN** 运维执行 `docker exec -i blog-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql` 等重放命令
- **THEN** 脚本内 `SET NAMES utf8mb4;` 保证重放数据不产生双重编码

### Requirement: 清卷重建后全库无乱码
执行 `docker compose down -v && docker compose up -d` 清卷重建后，全部数据源的中文内容 MUST 保持正确，不得出现 UTF-8→Latin-1 双重编码特征字符（`æ`/`å`/`ä` 等拉丁扩展字符簇）。

#### Scenario: 重建后扫描 MySQL 业务库
- **WHEN** 清卷重建完成后，以 utf8mb4 连接扫描 `spring-cloud-system` / `spring-cloud-blog` 两库全部表的数据字段、表注释（`TABLE_COMMENT`）与列注释（`COLUMN_COMMENT`）
- **THEN** 匹配正则 `[æåä]` 的记录数 MUST 为 0

#### Scenario: 重建后扫描其他数据源
- **WHEN** 清卷重建完成后，检查 PostgreSQL 评论库 `spring-cloud-blog` 中文数据、MongoDB 两个库（`spring-cloud-common`/`spring-cloud-blog`）四集合中文内容、Nacos `config_info` 配置内容
- **THEN** 均不得出现双重编码特征字符

### Requirement: 运行时写入中文不产生乱码
后端服务经 JDBC 写入 MySQL/PG、经 Mongo 客户端写入 MongoDB 的中文 MUST 保持正确，不得因连接字符集缺失产生乱码。

#### Scenario: 应用运行时写入中文
- **WHEN** 用户注册昵称、发布文章、发表评论等操作用户生成中文内容
- **THEN** 数据库存储的中文正确可读，无双重编码特征