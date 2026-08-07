# Tasks

## 1. 根因定位与配置补齐（脚本方案，已废弃）

- [x] 1.1 定位根因：`sca-dev` 命名空间仅 2 个配置，缺 gateway/system/article/comment 服务级配置导致 `UnsatisfiedDependencyException`
- [x] 1.2 初版以 `scripts/nacos-config-bootstrap.sh` 补齐 9 个配置（幂等 POST upsert）
- [x] 1.3 验证配置文件中文乱码（Windows Git Bash + curl 传参编码问题），改用临时文件方式传递修复
- [x] 1.4 发现并修复 Dubbo 3.3.6 + Nacos 认证兼容问题（registry/config-center/metadata-report 补 `username/password/namespace`）
- [x] 1.5 **方案调整**：用户反馈脚本增加启动复杂度，改为 docker-compose 初始化 SQL；删除脚本并回退文档

## 2. SQL 初始化方案（最终方案）

- [x] 2.1 用一次性工具从 Nacos 拉取 11 个配置（1 shared + 5 服务级 + 5 环境级）生成 `script/sql/mysql/03-nacos-config.sql`
- [x] 2.2 修复 shared/auth 既有配置的 GBK/UTF-8 乱码注释（重写为首行正确中文）
- [x] 2.3 SQL 含 `tenant_info`（sca-dev 命名空间）与 `config_info` 11 条 INSERT（`ON DUPLICATE KEY UPDATE` 幂等，含 md5）
- [x] 2.4 执行 SQL 到 nacos 库成功，验证 Nacos 配置正确（11 业务配置 + 4 Dubbo 自动配置）

## 3. 清理与验证

- [x] 3.1 清理残留 Java 进程（gateway PID 7800 / auth PID 31868，8080/8081 释放）
- [x] 3.2 命令行验证 system/article/comment 均启动成功并注册 Nacos（system 9.6s / article 12.9s / comment 12.8s），期间修复 Dubbo 认证问题
- [x] 3.3 删除 `scripts/nacos-config-bootstrap.sh`，回退 `scripts/README.md`，改写 `spring-cloud-alibaba/CLAUDE.md` §11.4 为 SQL 初始化说明

## 4. 文档与收尾

- [x] 4.1 `spring-cloud-alibaba/CLAUDE.md` §11.4 更新为"配置初始化来源与启动前核查"（SQL 单一数据源 + 核查清单 + Dubbo 认证注意）
- [x] 4.2 `scripts/README.md` 回退（移除脚本登记）