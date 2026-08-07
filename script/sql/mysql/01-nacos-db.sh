#!/bin/bash
# ============================================================
# Nacos 专用库与账号初始化（对齐 NACOS-配置与改造指南.md §4.1.1）
# 密码取自容器环境变量 NACOS_DB_PASSWORD（compose 从 .env 注入），
# docker-entrypoint-initdb.d 阶段 root 密码已应用（MYSQL_ROOT_PASSWORD），经 socket 带密码连接
# 挂载位置：script/sql/mysql/（compose 逐文件挂载）→ MySQL 容器 docker-entrypoint-initdb.d（01 号最先执行）
# ============================================================
set -e

mysql --protocol=socket -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS nacos DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'nacos'@'%' IDENTIFIED BY '${NACOS_DB_PASSWORD}';
GRANT ALL PRIVILEGES ON nacos.* TO 'nacos'@'%';
FLUSH PRIVILEGES;
SQL