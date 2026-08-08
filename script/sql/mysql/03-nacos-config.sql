-- ============================================================
-- Nacos 配置初始化（sca-dev 命名空间）
-- 单一数据源：Nacos 中全部共享/服务级/环境级配置的 SQL 快照
-- 挂载位置：script/sql/mysql/（compose 逐文件挂载） → MySQL 容器 docker-entrypoint-initdb.d（03 号，排在 02-nacos-schema.sql 之后）；
-- 已初始化环境手动执行：docker exec -i sca-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql
-- 幂等：ON DUPLICATE KEY UPDATE，重复执行覆盖更新
-- ============================================================

USE `nacos`;

-- 0. 连接字符集：必须 utf8mb4，否则重放时中文注释会被双重编码（UTF-8 字节按 latin1 读再按 utf8mb4 存），
--    导致 Nacos 返回的 YAML 含非法字节，客户端 snakeyaml 解析报 "special characters are not allowed"
SET NAMES utf8mb4;

-- 1. Nacos 认证用户（开发环境 nacos/nacos；生产必须替换为强密码并改此处默认值）
--    幂等：重复执行更新密码与角色，保证容器重建/清卷后 Nacos 认证可用
INSERT INTO `users` (`username`, `password`, `enabled`)
VALUES ('nacos', '$2a$10$EuWPZHzz32dJN7jexM34MOeYirDdFAZm2kuWj7VEOJhhZkDrxfvUu', 1)
ON DUPLICATE KEY UPDATE `password`=VALUES(`password`), `enabled`=VALUES(`enabled`);
INSERT INTO `roles` (`username`, `role`)
VALUES ('nacos', 'ROLE_ADMIN')
ON DUPLICATE KEY UPDATE `role`=VALUES(`role`);

-- 2. 命名空间 sca-dev（若不存在则创建）
INSERT INTO `tenant_info` (`kp`, `tenant_id`, `tenant_name`, `tenant_desc`, `create_source`, `gmt_create`, `gmt_modified`)
VALUES ('1', 'sca-dev', 'sca-dev', 'dev', 'nacos', UNIX_TIMESTAMP()*1000, UNIX_TIMESTAMP()*1000)
ON DUPLICATE KEY UPDATE `tenant_name`=VALUES(`tenant_name`), `tenant_desc`=VALUES(`tenant_desc`), `gmt_modified`=VALUES(`gmt_modified`);

-- 2. 配置（组 DEFAULT_GROUP，命名空间 sca-dev，类型 yaml）
-- dataId=spring-cloud-shared.yaml｜消费方：全部 5 个服务（gateway/auth/system/article/comment）｜作用层：共享层
-- 内容：Redis 连接（被 Spring Data Redis 消费，key=spring.data.redis.*）、Argon2id 密码参数（被 PasswordEncoderConfig 消费，key=security.password.argon2.*）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-shared.yaml', 'DEFAULT_GROUP', '# 全服务共享配置（sca-dev 命名空间）
security:
  password:
    argon2:
      memory: 16384
      iterations: 3
      parallelism: 2
      key-length: 32
      salt-length: 16

spring:
  data:
    redis:
      host: ${REDIS_HOST:127.0.0.1}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASSWORD:rootpass}
      database: 0', '49969de13df7ca33f11ff1d39bb49983', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '全服务共享配置（Redis/Argon2）', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-gateway.yaml｜消费方：spring-cloud-gateway｜作用层：服务级（路由表在本地 application.yml，本 dataId 承载共享之外的 Sa-Token 网关侧基础项）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-gateway.yaml', 'DEFAULT_GROUP', '# ==================== gateway 网关服务级配置（sca-dev） ====================
# 路由定义在 spring-cloud-gateway/src/main/resources/application.yml（本地）。
# 本配置承载共享配置之外的服务级项：Sa-Token 网关侧基础项。
sa-token:
  token-name: Authorization
  token-prefix: Bearer
  timeout: 7200
  is-read-cookie: false
  is-read-header: true
  token-style: random-128
  is-log: false

#8c638b6a872b5c1d528d7a1c78f2b6f1 消费，命中路径跳过 Token 校验）
gateway:
  security:
    ignore-paths:
      - /api/auth/**
      - /api/articles/**
      - /api/comments/**
      - /api/system/public/**
      - /actuator/health
      - /doc.html
      - /v3/api-docs/**
      - /webjars/**', '3f5effafc0019e72f4f4527a122b3bb4', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '网关服务级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-auth.yaml｜消费方：spring-cloud-auth｜作用层：服务级（Sa-Token 鉴权/风控参数/Dubbo 注册；超管已迁移为数据库用户，不再配置）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-auth.yaml', 'DEFAULT_GROUP', '# auth 认证中心服务配置（sca-dev 命名空间）
spring:
  data:
    mongodb:
      uri: ${MONGO_URI:mongodb://root:${MONGO_INITDB_ROOT_PASSWORD:Mongo-2026-Dev}@127.0.0.1:27017/sca_log?authSource=admin}
  datasource:
    dynamic:
      primary: master
      strict: false
      datasource:
        master:
          driver-class-name: com.mysql.cj.jdbc.Driver
          url: jdbc:mysql://127.0.0.1:3306/sca_system?useUnicode=true&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
          username: root
          password: ${MYSQL_PASSWORD:root}

mybatis-plus:
  configuration:
    map-underscore-to-camel-case: true
  global-config:
    db-config:
      id-type: assign_id
      logic-delete-field: deleted
      logic-delete-value: 1
      logic-not-delete-value: 0

sa-token:
  token-name: Authorization
  token-prefix: Bearer
  timeout: 7200
  is-concurrent: false
  is-kickout: true
  is-read-cookie: false
  is-read-header: true
  token-style: random-128
  is-log: false

# Dubbo：consumer 侧配置（StpInterface 经 @DubboReference 调用 system 的 UserRpcService）。
# 注：Nacos 已开启认证，registry/config-center/metadata-report 三处都必须显式传
# username/password/namespace，否则 Dubbo 的 Nacos 客户端做 server status check 时
# 401 失败（报 "Failed to create nacos config service client"）。
dubbo:
  application:
    name: spring-cloud-auth
  registry:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  config-center:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  metadata-report:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  consumer:
    check: false
    timeout: 3000

', '98da66d2ee0cabcf7cbc5a7896ca463f', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '认证中心服务级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-system.yaml｜消费方：spring-cloud-system｜作用层：服务级（dynamic-datasource 主数据源/MyBatis-Plus/Flyway/MongoDB）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-system.yaml', 'DEFAULT_GROUP', '# ==================== system 系统管理服务级配置（sca-dev） ====================
# 契约对齐 spring-cloud-auth.yaml：dynamic-datasource 主数据源 + MyBatis-Plus + Sa-Token
spring:
  data:
    mongodb:
      uri: ${MONGO_URI:mongodb://root:${MONGO_INITDB_ROOT_PASSWORD:Mongo-2026-Dev}@127.0.0.1:27017/sca_log?authSource=admin}
  # Flyway 数据库迁移：启动时自动执行 db/migration 建表（现库经 down -v 重建后为空，baseline 无副作用）
  # 注：system/article/comment 共享 sca_system 库，各服务必须用独立 history 表，避免版本号冲突；
  # baseline-version=0 保证库非空（其他服务已建表）时不被 baseline 跳过本服务的 V1.0.0
  flyway:
    enabled: true
    baseline-on-migrate: true
    baseline-version: 0
    table: flyway_schema_history_system
  datasource:
    dynamic:
      primary: master
      strict: false
      datasource:
        master:
          driver-class-name: com.mysql.cj.jdbc.Driver
          url: jdbc:mysql://127.0.0.1:3306/sca_system?useUnicode=true&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
          username: root
          password: ${MYSQL_PASSWORD:root}

mybatis-plus:
  configuration:
    map-underscore-to-camel-case: true
  global-config:
    db-config:
      id-type: assign_id
      logic-delete-field: deleted
      logic-delete-value: 1
      logic-not-delete-value: 0

sa-token:
  token-name: X-Login-Id
  timeout: 7200
  is-concurrent: false
  is-kickout: true
  is-read-cookie: false
  is-read-header: true
  token-style: random-128
  is-log: false

# Dubbo：暴露 UserRpcService（供 StpInterface 权限查询），注册中心复用 Nacos。
# 注：Nacos 已开启认证，registry/config-center/metadata-report 三处都必须显式传
# username/password/namespace，否则 Dubbo 的 Nacos 客户端做 server status check 时
# 401 失败（报 "Failed to create nacos config service client"）。
dubbo:
  application:
    name: spring-cloud-system
  protocol:
    name: tri
    port: 20882
  registry:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  config-center:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  metadata-report:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  consumer:
    check: false
    timeout: 3000

# XXL-JOB 执行器：注册为 sca-system 执行器（端口 10000），Admin 地址/accessToken 走环境变量
xxl:
  job:
    admin:
      addresses: ${XXL_JOB_ADMIN_ADDRESSES:http://127.0.0.1:8099/}
    accessToken: ${XXL_JOB_ACCESS_TOKEN:default_token}
    executor:
      appname: sca-system
      port: 10000
      logpath: ${XXL_JOB_EXECUTOR_LOG_PATH:./logs/xxl-job/jobhandler}
      logretentiondays: 30', '940f9e89777713985305cd2e65d2636c', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '系统管理服务级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-article.yaml｜消费方：spring-cloud-article｜作用层：服务级（数据源/ES 连接 spring.elasticsearch.*/热度权重 blog.hot.* 被 HotWeightProperties 消费/ES 同步开关 app.es.* 被 EsIndexInitializer 消费）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-article.yaml', 'DEFAULT_GROUP', '# ==================== article 文章服务级配置（sca-dev） ====================
# 契约对齐 spring-cloud-auth.yaml：dynamic-datasource 主数据源 + MyBatis-Plus + Sa-Token
spring:
  data:
    mongodb:
      uri: ${MONGO_URI:mongodb://root:${MONGO_INITDB_ROOT_PASSWORD:Mongo-2026-Dev}@127.0.0.1:27017/sca_log?authSource=admin}
  # Elasticsearch 全文检索连接（文章索引 blog_article；凭据走环境变量，禁止硬编码）
  elasticsearch:
    uris: ${ES_URI:http://127.0.0.1:9200}
    username: ${ES_USERNAME:elastic}
    password: ${ES_PASSWORD:}
  # Flyway 数据库迁移：启动时自动执行 db/migration 建表（含 portal_content 公开内容表）
  # 注：system/article/comment 共享 sca_system 库，各服务必须用独立 history 表，避免版本号冲突；
  # baseline-version=0 保证库非空（其他服务已建表）时不被 baseline 跳过本服务的 V1.0.0
  flyway:
    enabled: true
    baseline-on-migrate: true
    baseline-version: 0
    # 校验关闭：开发期脚本会被修改（如补注释），已应用迁移的 checksum 会过期，跳过校验避免启动失败
    validate-on-migrate: false
    table: flyway_schema_history_article
  datasource:
    dynamic:
      primary: master
      strict: false
      datasource:
        master:
          driver-class-name: com.mysql.cj.jdbc.Driver
          url: jdbc:mysql://127.0.0.1:3306/sca_system?useUnicode=true&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
          username: root
          password: ${MYSQL_PASSWORD:root}

mybatis-plus:
  configuration:
    map-underscore-to-camel-case: true
  global-config:
    db-config:
      id-type: assign_id
      logic-delete-field: deleted
      logic-delete-value: 1
      logic-not-delete-value: 0

sa-token:
  token-name: X-Login-Id
  timeout: 7200
  is-concurrent: false
  is-kickout: true
  is-read-cookie: false
  is-read-header: true
  token-style: random-128
  is-log: false

# Dubbo：暴露 ArticleRpcService（供 comment 校验文章存在），注册中心复用 Nacos。
# 注：Nacos 已开启认证，registry/config-center/metadata-report 三处都必须显式传
# username/password/namespace，否则 Dubbo 的 Nacos 客户端做 server status check 时
# 401 失败（报 "Failed to create nacos config service client"）。
dubbo:
  application:
    name: spring-cloud-article
  protocol:
    name: tri
    port: 20893
  registry:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  config-center:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  metadata-report:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  consumer:
    check: false
    timeout: 3000

# 热度排序权重（HotWeightProperties，可动态调整）
blog:
  hot:
    views: 1.0
    likes: 3.0
    favorites: 4.0
    comments: 2.0

# ES 启动全量同步开关（true=启动时全量灌入已发布文章；false=仅建索引，靠手动端点 /articles/es-sync）
app:
  es:
    full-sync-on-start: true

# XXL-JOB 执行器：注册为 sca-article 执行器（端口 10011），Admin 地址/accessToken 走环境变量
xxl:
  job:
    admin:
      addresses: ${XXL_JOB_ADMIN_ADDRESSES:http://127.0.0.1:8099/}
    accessToken: ${XXL_JOB_ACCESS_TOKEN:default_token}
    executor:
      appname: sca-article
      port: 10011
      logpath: ${XXL_JOB_EXECUTOR_LOG_PATH:./logs/xxl-job/jobhandler}
      logretentiondays: 30', 'd9b9ef9e7eb0ca92a457de0c3def2953', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '文章服务级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-comment.yaml｜消费方：spring-cloud-comment｜作用层：服务级（PG 数据源/ES 连接/ES 同步开关 app.es.* 被 EsIndexInitializer 消费）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-comment.yaml', 'DEFAULT_GROUP', '# ==================== comment 评论服务级配置（sca-dev） ====================
# 契约对齐 spring-cloud-auth.yaml：dynamic-datasource 主数据源 + MyBatis-Plus + Sa-Token
spring:
  # Elasticsearch 全文检索连接（评论索引 blog_comment；凭据走环境变量，禁止硬编码）
  elasticsearch:
    uris: ${ES_URI:http://127.0.0.1:9200}
    username: ${ES_USERNAME:elastic}
    password: ${ES_PASSWORD:}
  # Flyway 数据库迁移：数据源已切 PostgreSQL（专库 sca_comment），启动时自动建表；
  # 独立 history 表避免与共享库服务的版本号纠缠
  flyway:
    enabled: true
    baseline-on-migrate: true
    baseline-version: 0
    # 校验关闭：开发期脚本会被修改（如补注释），已应用迁移的 checksum 会过期，跳过校验避免启动失败
    validate-on-migrate: false
    table: flyway_schema_history_comment
  datasource:
    dynamic:
      primary: master
      strict: false
      datasource:
        master:
          driver-class-name: org.postgresql.Driver
          url: jdbc:postgresql://127.0.0.1:5432/sca_comment?useUnicode=true&characterEncoding=UTF-8
          username: postgres
          password: ${POSTGRES_PASSWORD:postgres}

mybatis-plus:
  configuration:
    map-underscore-to-camel-case: true
  global-config:
    db-config:
      id-type: assign_id
      logic-delete-field: deleted
      logic-delete-value: 1
      logic-not-delete-value: 0

sa-token:
  token-name: X-Login-Id
  timeout: 7200
  is-concurrent: false
  is-kickout: true
  is-read-cookie: false
  is-read-header: true
  token-style: random-128
  is-log: false

# Dubbo：暴露 CommentRpcService（供 article 统计评论数），注册中心复用 Nacos。
# 注：Nacos 已开启认证，registry/config-center/metadata-report 三处都必须显式传
# username/password/namespace，否则 Dubbo 的 Nacos 客户端做 server status check 时
# 401 失败（报 "Failed to create nacos config service client"）。
dubbo:
  application:
    name: spring-cloud-comment
  protocol:
    name: tri
    port: 20894
  registry:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  config-center:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  metadata-report:
    address: nacos://${NACOS_ADDR:127.0.0.1:8848}
    parameters:
      username: ${NACOS_USERNAME:nacos}
      password: ${NACOS_PASSWORD:nacos}
      namespace: ${NACOS_NAMESPACE:sca-dev}
  consumer:
    check: false
    timeout: 3000

# XXL-JOB 执行器：注册为 sca-comment 执行器（端口 10012），Admin 地址/accessToken 走环境变量
xxl:
  job:
    admin:
      addresses: ${XXL_JOB_ADMIN_ADDRESSES:http://127.0.0.1:8099/}
    accessToken: ${XXL_JOB_ACCESS_TOKEN:default_token}
    executor:
      appname: sca-comment
      port: 10012
      logpath: ${XXL_JOB_EXECUTOR_LOG_PATH:./logs/xxl-job/jobhandler}
      logretentiondays: 30

# ES 启动全量同步开关（true=启动时全量灌入已审核评论；false=仅建索引，靠手动端点 /es-sync）
app:
  es:
    full-sync-on-start: true', '1b9efcb10e70e1f89b1ed915fea6dfb8', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '评论服务级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-gateway-dev.yaml｜消费方：spring-cloud-gateway（dev profile）｜作用层：环境级（优先级最高，覆盖服务级/共享级，当前为预留扩展位）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-gateway-dev.yaml', 'DEFAULT_GROUP', '# ==================== gateway dev 环境级配置（sca-dev） ====================
# 环境级配置优先级最高，覆盖服务级/共享级。
# 当前 dev 环境无覆盖项，预留扩展位（如日志级别、调试开关、本地端点）。
# 示例：
# logging:
#   level:
#     com.xytang: debug', '9d168c4c7686760ef15ea0283ee5c914', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '网关 dev 环境级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-auth-dev.yaml｜消费方：spring-cloud-auth（dev profile）｜作用层：环境级（优先级最高，覆盖服务级/共享级）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-auth-dev.yaml', 'DEFAULT_GROUP', '# ==================== auth dev 环境级配置（sca-dev） ====================
# 环境级配置优先级最高，覆盖服务级/共享级。
# 当前 dev 环境无覆盖项，预留扩展位（如日志级别、调试开关、本地端点）。
# 示例：
# logging:
#   level:
#     com.xytang: debug', '46b44d7633ddcec56fa78ab44ec06ba9', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '认证中心 dev 环境级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-system-dev.yaml｜消费方：spring-cloud-system（dev profile）｜作用层：环境级（优先级最高，覆盖服务级/共享级）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-system-dev.yaml', 'DEFAULT_GROUP', '# ==================== system dev 环境级配置（sca-dev） ====================
# 环境级配置优先级最高，覆盖服务级/共享级。
# 当前 dev 环境无覆盖项，预留扩展位（如日志级别、调试开关、本地端点）。
# 示例：
# logging:
#   level:
#     com.xytang: debug', '040be01a45ac29f250d7ca781585f7ac', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '系统管理 dev 环境级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-article-dev.yaml｜消费方：spring-cloud-article（dev profile）｜作用层：环境级（优先级最高，覆盖服务级/共享级）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-article-dev.yaml', 'DEFAULT_GROUP', '# ==================== article dev 环境级配置（sca-dev） ====================
# 环境级配置优先级最高，覆盖服务级/共享级。
# 当前 dev 环境无覆盖项，预留扩展位（如日志级别、调试开关、本地端点）。
# 示例：
# logging:
#   level:
#     com.xytang: debug', 'aff78c4e9408fdf558ff3e8651c9118f', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '文章 dev 环境级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

-- dataId=spring-cloud-comment-dev.yaml｜消费方：spring-cloud-comment（dev profile）｜作用层：环境级（优先级最高，覆盖服务级/共享级）
INSERT INTO `config_info` (`data_id`, `group_id`, `content`, `md5`, `gmt_create`, `gmt_modified`, `src_user`, `src_ip`, `app_name`, `tenant_id`, `c_desc`, `c_use`, `effect`, `type`, `c_schema`, `encrypted_data_key`)
VALUES ('spring-cloud-comment-dev.yaml', 'DEFAULT_GROUP', '# ==================== comment dev 环境级配置（sca-dev） ====================
# 环境级配置优先级最高，覆盖服务级/共享级。
# 当前 dev 环境无覆盖项，预留扩展位（如日志级别、调试开关、本地端点）。
# 示例：
# logging:
#   level:
#     com.xytang: debug', '94ef8ef2133cdd8b5718effe1f9fc99b', NOW(), NOW(), NULL, '127.0.0.1', NULL, 'sca-dev', '评论 dev 环境级配置', NULL, NULL, 'yaml', NULL, '')
ON DUPLICATE KEY UPDATE `content`=VALUES(`content`), `md5`=VALUES(`md5`), `gmt_modified`=VALUES(`gmt_modified`), `type`=VALUES(`type`);

