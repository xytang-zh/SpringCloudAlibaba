# Tasks — consolidate-blog-service

> 分 3 个 Phase，每 Phase 结束可独立编译/启动验证。涉及前后端契约的任务，两侧都须完成验证。

## Phase 1：article + comment → blog（后端合并）

### 1.1 新建 blog 模块骨架

- [x] 1.1.1 `spring-cloud-services/pom.xml` 的 `<modules>` 移除 `spring-cloud-article`、`spring-cloud-comment`，新增 `spring-cloud-blog`
      · 验收：`mvn validate -pl spring-cloud-services` 通过
- [x] 1.1.2 新建 `spring-cloud-blog/pom.xml`：合并 article + comment 依赖（含 `mysql-connector-j`、`postgresql`、ES、XXL-JOB），父 POM 声明 `com.xytang:spring-cloud-alibaba:1.0-SNAPSHOT`，禁止覆盖版本
      · 验收：`mvn dependency:tree -pl spring-cloud-blog -am` 可见全部依赖且无版本覆盖
- [x] 1.1.3 新建启动类 `com.xytang.blog.SpringCloudBlogApplication`（`@EnableDubbo`、`@MapperScan("com.xytang.blog.**.mapper")`）
      · 验收：`mvn compile -pl spring-cloud-blog -am` 通过

### 1.2 搬移文章代码

- [x] 1.2.1 将 `spring-cloud-article/src` 整包搬入 `spring-cloud-blog`，包名 `com.xytang.article.*` → `com.xytang.blog.article.*`（controller/service/mapper/entity/dto/vo/es/job）
      · 验收：`grep -r "com.xytang.article" spring-cloud-blog` 无残留；`mvn compile` 通过
- [x] 1.2.2 搬运文章 Flyway 迁移脚本与默认配置（数据源走 master），确认 `flyway_schema_history_blog` 历史表命名
      · 验收：blog 启动后文章表在 MySQL `sca_system` 正常迁移

### 1.3 搬移评论代码 + 双数据源标注

- [x] 1.3.1 将 `spring-cloud-comment/src` 整包搬入 `spring-cloud-blog`，包名 `com.xytang.comment.*` → `com.xytang.blog.comment.*`
      · 验收：`grep -r "com.xytang.comment" spring-cloud-blog` 无残留；`mvn compile` 通过
- [x] 1.3.2 评论 Mapper/Service 标注 `@DS("comment")`（PG 数据源），启动类/配置确认 `@MapperScan` 覆盖
      · 验收：评论接口读写落在 PG `sca_comment`，文章接口读写落在 MySQL
- [x] 1.3.3 评论 Flyway（PG 方言）迁移脚本合并进 blog，历史表命名区别于 MySQL 侧，防方言串库
      · 验收：blog 启动后 PG `t_comment` 表正常，MySQL/PG 迁移脚本互不干扰

### 1.4 双数据源配置与启动验证

- [x] 1.4.1 Nacos 新增 `spring-cloud-blog.yaml`：`spring.datasource.dynamic` 配置 `master`(MySQL) + `comment`(PG)，ES 连接、XXL-JOB、Dubbo consumer 配置
      · 验收：blog 启动，`/actuator/health` 正常，无数据源初始化异常
- [x] 1.4.2 本地起 blog + 基础设施，验证文章列表/详情、评论列表/发表接口经网关 `lb://spring-cloud-blog` 可用
      · 验收：`curl http://localhost:8080/api/articles?page=1` 与 `curl http://localhost:8080/api/comments/...` 返回 `R<T>`

### 1.5 RPC 契约收敛 + 评论数一致性

- [x] 1.5.1 删除 `spring-cloud-common-dubbo` 中 `ArticleRpcService`、`CommentRpcService` 接口及其 DTO；保留 `UserRpcService`
      · 验收：`grep -r "ArticleRpcService\|CommentRpcService" spring-cloud-alibaba` 无残留；`mvn clean install -DskipTests` 通过
- [x] 1.5.2 文章存在校验本地化：comment 服务内直接查 `t_article`，不发的文章返回业务错误
      · 验收：对不存在文章 ID 发评论返回业务错误，文章不落库
- [x] 1.5.3 评论数改 Redis 计数：审核 APPROVED → `INCR(blog:comment:count:{articleId})`，REJECTED/DELETED → `DECR`，PENDING 不计；文章详情优先读 Redis 回填，miss 读 MySQL
      · 验收：审核通过后详情评论数 +1，驳回/删除 -1，PENDING 不计数
- [x] 1.5.4 评论数定时回写：复用/新增 XXL-JOB，扫描 Redis 计数差异批量 `UPDATE t_article.comment_count` 后清零
      · 验收：手动触发 Job 后 MySQL 评论数字段与 Redis 计数一致

### 1.6 网关路由更新

- [x] 1.6.1 Nacos `spring-cloud-gateway.yaml`：`/api/articles/**`、`/api/comments/**` 转发目标改 `lb://spring-cloud-blog`
      · 验收：`curl http://localhost:8080/api/articles?page=1` 与 `curl http://localhost:8080/api/comments?page=1` 均落到 blog
- [x] 1.6.2 确认无指向已删除服务的遗留路由
      · 验收：`spring-cloud-gateway.yaml` 无 `spring-cloud-article`/`spring-cloud-comment` 引用

### 1.7 ES 与 XXL-JOB 收敛

- [x] 1.7.1 blog 统一初始化 `blog_article` + `blog_comment` 两个索引，文章/评论 ES 同步逻辑合并
      · 验收：blog 启动后 `curl :9200/_cat/indices` 见两个索引；文章/评论可被搜索
- [x] 1.7.2 XXL-JOB 执行器合并为 `sca-blog`（10011），原 article/comment 任务（ES 增量/补偿、阅读量回写、浏览历史清理、评论 ES 同步）迁入
      · 验收：XXL-JOB Admin 见 `sca-blog` 执行器，原任务注册成功

### 1.8 Nacos 配置快照整合

- [x] 1.8.1 删除 `spring-cloud-article*.yaml` / `spring-cloud-comment*.yaml` 4 个 dataId（含运行环境 + SQL 快照），新增 `spring-cloud-blog*.yaml`
      · 验收：`sca-dev` 命名空间与 `script/sql/mysql/03-nacos-config.sql` 一致，无 article/comment 残留
- [x] 1.8.2 更新 `03-nacos-config.sql` 中注释（5 服务 → 4 服务）与网关路由 dataId
      · 验收：`README`/`CLAUDE.md` 提及的服务数与配置快照一致

## Phase 2：私信迁入 blog

### 2.1 chat 包搬移

- [x] 2.1.1 `com.xytang.system.chat.*`（config/ws/handler）与 `ChatController`、`ChatService`、`ChatConversation`/`ChatMessage` 实体、`Chat*Mapper`、DTO/VO 搬入 `com.xytang.blog.chat.*`
      · 验收：`grep -r "com.xytang.system.chat" spring-cloud-alibaba` 无残留；`mvn compile` 通过
- [x] 2.1.2 `ChatController` 路径由 `/api/system/chats` 改为 `/api/blog/chats`，私信表 `t_chat_conversation`/`t_chat_message` 仍连 MySQL master
      · 验收：`grep -r "system/chats" spring-cloud-blog` 无残留

### 2.2 网关私信路由更新

- [x] 2.2.1 Nacos 网关配置新增 `/api/blog/**` → `lb://spring-cloud-blog`（StripPrefix=2），`/ws/chat` 转发目标改 `lb:ws://spring-cloud-blog`
      · 验收：`curl http://localhost:8080/api/blog/chats/conversations`（带 token）返回 `R<T>`；`ws://localhost:8080/ws/chat?token=xxx` 可建立连接
- [x] 2.2.2 移除/system 网关侧 `/api/system/chats/**` 路由（若存在）
      · 验收：网关无指向 system 的 chats 路由

### 2.3 前端消费方对齐

- [x] 2.3.1 `vue-web-ui/packages/api/src/services/chat.ts` 全部 `/api/system/chats` → `/api/blog/chats`
      · 验收：`grep -r "system/chats" vue-web-ui` 无残留；`pnpm typecheck` 通过
- [x] 2.3.2 检查 `Chats.vue`、菜单、路由中私信入口对 API 路径的引用并同步
      · 验收：浏览器打开私信页，会话列表/消息收发/未读清零正常

## Phase 3：清理与文档

### 3.1 残留清理

- [x] 3.1.1 删除 `spring-cloud-article/`、`spring-cloud-comment/` 目录（含各自 CLAUDE.md）
      · 验收：`git status` 中删除项符合预期，无逻辑残留
- [x] 3.1.2 清理 `spring-cloud-system` 中所有 chat 相关类与依赖（websocket 依赖等如无其他消费一并移除）
      · 验收：system 编译通过，无 chat 引用

### 3.2 文档同步

- [x] 3.2.1 更新仓库根、`spring-cloud-alibaba`、`spring-cloud-services`、`spring-cloud-system` 的 CLAUDE.md：服务清单、端口分配表、技术栈映射表、服务间通信
      · 验收：文档与 `project-structure` spec 一致（3 业务服务 → 2 业务服务）
- [x] 3.2.2 同步主 specs：`project-structure`（服务与职责边界）、`dubbo-rpc`（移除双向 RPC）、`blog-domain`（归属服务变更）、`comment-postgres`/`es-fulltext-search`/`xxl-job-integration`
      · 验收：主 specs 与本次 delta specs 无冲突

### 3.3 端到端验证

- [x] 3.3.1 后端全量编译 + 阿里规范校验：`mvn clean install -DskipTests` + `mvn checkstyle:check -pl spring-cloud-blog`
      · 验收：build 与 checkstyle 均通过
- [x] 3.3.2 前端 `pnpm typecheck` + `pnpm lint` 通过
      · 验收：无类型错误与 lint 告警
- [x] 3.3.3 本地起基础设施 + 4 个后端服务 + 前端，验证：文章/评论/搜索/私信收发/私信未读/WS 推送全链路
      · 验收：浏览器实测通过，XXL-JOB 定时任务正常，评论数一致