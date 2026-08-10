#!/bin/bash
# ============================================================
# 基础设施与业务库初始化（对齐 NACOS-配置与改造指南.md §4.1.1）
# 1) nacos 库 + nacos 账号：密码取自容器环境变量 NACOS_DB_PASSWORD（compose 从 .env 注入）
# 2) 业务库 spring-cloud-system / spring-cloud-blog：官方镜像 MYSQL_DATABASE 仅能建一个库，
#    故在此一并创建（「库名=模块名」规范）；业务表/种子由 04/05/07 脚本统一创建，本脚本只建库
# docker-entrypoint-initdb.d 阶段 root 密码已应用（MYSQL_ROOT_PASSWORD），经 socket 带密码连接
# 挂载位置：script/sql/mysql/（compose 逐文件挂载）→ MySQL 容器 docker-entrypoint-initdb.d（01 号最先执行）
# ============================================================
set -e

# 显式 utf8mb4 连接：容器内 mysql 客户端默认 latin1，缺此参数时后续中文脚本会双重编码乱码
mysql --protocol=socket -uroot -p"${MYSQL_ROOT_PASSWORD}" --default-character-set=utf8mb4 <<SQL
CREATE DATABASE IF NOT EXISTS nacos DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
-- 库名含连字符（库名=模块名），MySQL 必须用反引号包裹标识符
CREATE DATABASE IF NOT EXISTS \`spring-cloud-system\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS \`spring-cloud-blog\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'nacos'@'%' IDENTIFIED BY '${NACOS_DB_PASSWORD}';
GRANT ALL PRIVILEGES ON nacos.* TO 'nacos'@'%';
FLUSH PRIVILEGES;
SQL