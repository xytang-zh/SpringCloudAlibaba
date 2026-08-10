## Purpose

定义「博客服务合并」能力面：将 `spring-cloud-article` 与 `spring-cloud-comment` 合并为 `spring-cloud-blog` 后的服务结构、数据源归属、跨库一致性、RPC 收敛与配置契约，作为合并实施与验收的基线。

## Requirements

### Requirement: 博客服务模块结构

系统 SHALL 将 `spring-cloud-article`（HTTP 8093）与 `spring-cloud-comment`（HTTP 8094）合并为单一服务 `spring-cloud-blog`（HTTP 8093 / Dubbo 20893 / XXL-JOB 10011），删除原两个服务模块；`spring-cloud-blog` SHALL 以 `com.xytang.blog` 为顶级包，按技术分层（config / controller / service(+impl) / mapper / entity / dto / vo / es / job / rpc / ws / exception）直接平铺承载原文章与评论代码，不再划分 `article` / `comment` 子包，加入 `spring-cloud-services` 聚合 POM。

#### Scenario: 合并后服务清单

- **WHEN** 查看 `spring-cloud-services/pom.xml` 的 `<modules>` 与端口分配表
- **THEN** 存在 `spring-cloud-system`（8082）、`spring-cloud-blog`（8093）；不存在 `spring-cloud-article`、`spring-cloud-comment` 及其端口 8094/20894/10012

#### Scenario: 博客服务可启动

- **WHEN** 以 dev profile 启动 `spring-cloud-blog`
- **THEN** 服务注册到 Nacos（`sca-dev` 命名空间），HTTP 8093 健康检查通过，文章与评论相关接口可用

#### Scenario: 包结构按技术分层平铺

- **WHEN** 检查 `spring-cloud-blog` 的 `src/main/java/com/xytang/blog/` 目录
- **THEN** 不存在 `article` / `comment` 子包目录；controller/service/mapper/entity 等技术分层目录直接位于 `com.xytang.blog` 下，原文章与评论类（如 ArticleController、CommentController）平铺于相应分层目录中

### Requirement: 双数据源归属

`spring-cloud-blog` SHALL 通过动态数据源同时连接 MySQL `sca_system`（默认数据源 master，承载文章/分类/标签/互动）与 PostgreSQL `sca_comment`（数据源 comment，承载评论表 `t_comment`）；评论相关的 Mapper/Service SHALL 使用 comment 数据源，其余使用 master 数据源。

#### Scenario: 评论操作走 PG 数据源

- **WHEN** 用户发表/查询评论
- **THEN** 数据读写落在 PostgreSQL `sca_comment` 库，评论接口正常返回

#### Scenario: 文章操作走 MySQL 数据源

- **WHEN** 用户发布/查询文章
- **THEN** 数据读写落在 MySQL `sca_system` 库，文章接口正常返回

### Requirement: 跨库评论数一致性

系统 SHALL 保证文章评论数与评论实际状态一致：评论审核通过（APPROVED）SHALL 使该文章评论数 +1，驳回（REJECTED）或删除（DELETED）SHALL 使评论数 -1；评论数 SHALL 通过 Redis 计数 + 定时回写 MySQL 的方式维护（文章详情优先读 Redis，miss 时读 MySQL 并回填），不使用跨库声明式事务。

#### Scenario: 评论审核通过计数

- **WHEN** 管理员将某文章的一条 PENDING 评论审核为 APPROVED
- **THEN** 该文章评论数 +1，文章详情与列表展示的评论数同步更新

#### Scenario: 评论驳回或删除减数

- **WHEN** 一条已 APPROVED 的评论被驳回或删除
- **THEN** 该文章评论数 -1，且 PENDING 状态的评论不参与计数

#### Scenario: 评论数最终回写

- **WHEN** 定时回写任务执行且 Redis 中存在计数差异
- **THEN** MySQL `t_article.comment_count` 按差异批量更新并清零 Redis 计数，文章详情可读到一致评论数

### Requirement: RPC 契约收敛

系统 SHALL 移除 article 与 comment 之间的双向 Dubbo 调用（`ArticleRpcService.existsById`、`CommentRpcService.countByArticleId`），其能力由 blog 服务内部本地实现；`spring-cloud-common-dubbo` SHALL 保留 `UserRpcService`（blog 作为 consumer 经 Dubbo 调 system 获取用户信息）。

#### Scenario: 合并后无跨服务文章校验

- **WHEN** 用户对一篇不存在的文章发表评论
- **THEN** blog 服务本地校验文章不存在并返回业务错误，不依赖任何跨服务 RPC

#### Scenario: 评论数不再经 RPC 聚合

- **WHEN** 用户请求文章详情
- **THEN** 评论数来自 Redis/MySQL 本地读取，不发起对 comment 服务的 RPC 调用

#### Scenario: 用户信息 RPC 保留

- **WHEN** blog 服务展示文章作者或私信对方信息
- **THEN** 经 `UserRpcService` 从 system 获取用户名/头像，调用正常

### Requirement: 网关路由与端口

网关 SHALL 将 `/api/articles/**`、`/api/comments/**` 转发至 `spring-cloud-blog`，并承载 `/api/blog/**` 前缀路由；`/ws/chat` WebSocket 转发目标 SHALL 由 system 改为 `spring-cloud-blog`；blog 服务端口分配为 HTTP 8093 / Dubbo 20893 / XXL-JOB 执行器 10011。

#### Scenario: 文章评论接口经网关可用

- **WHEN** 前端请求 `GET /api/articles?page=1` 与 `GET /api/comments?page=1`
- **THEN** 网关分别转发至 blog 服务，返回 `R<T>` 分页结果

#### Scenario: 网关路由指向合并后服务

- **WHEN** 查看 `spring-cloud-gateway.yaml` 路由表
- **THEN** `/api/articles/**`、`/api/comments/**`、`/api/blog/**` 的转发目标均为 `lb://spring-cloud-blog`，无指向已删除服务的路由

### Requirement: 全文检索与定时任务收敛

`spring-cloud-blog` SHALL 统一管理文章索引 `blog_article` 与评论索引 `blog_comment` 的初始化与增量同步；XXL-JOB 执行器 SHALL 合并为单一 `sca-blog` 执行器（端口 10011），承载原 article 与 comment 的全部定时任务（ES 增量同步/补偿、阅读量回写、浏览历史清理、评论 ES 同步、日志归档）。

#### Scenario: 双索引统一管理

- **WHEN** blog 服务启动并初始化 ES 索引
- **THEN** `blog_article` 与 `blog_comment` 两个索引均被创建，文章与评论可被全文检索

#### Scenario: 定时任务合并执行

- **WHEN** 查看 XXL-JOB Admin 执行器
- **THEN** 存在 `sca-blog` 执行器（10011），原 sca-article（10011）与 sca-comment（10012）执行器不再注册，原任务归属该执行器

### Requirement: Nacos 配置整合

系统 SHALL 删除 `spring-cloud-article*.yaml`、`spring-cloud-comment*.yaml` 配置，新增 `spring-cloud-blog.yaml`（双数据源/ES/XXL-JOB/Dubbo consumer）与 `spring-cloud-blog-dev.yaml`，并同步更新 `spring-cloud-gateway.yaml` 路由与 `script/sql/mysql/03-nacos-config.sql` 快照，保证运行时配置与快照一致。

#### Scenario: 配置快照与运行时一致

- **WHEN** 在 `sca-dev` 命名空间对照 `03-nacos-config.sql` 检查
- **THEN** 存在 `spring-cloud-blog.yaml` 与 `spring-cloud-blog-dev.yaml`，不存在 article/comment 的 4 个 dataId；网关路由指向 blog

#### Scenario: 配置缺失不中断启动

- **WHEN** blog 服务启动但环境级配置缺失
- **THEN** `optional:` 前缀保证启动不中断，服务级配置（数据源/ES）完整加载