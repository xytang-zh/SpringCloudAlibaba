## Why

当前后端 3 个业务服务存在两个结构性问题：

1. **article 与 comment 过度拆分且强耦合**：两者均属「博客内容域」（同源 `blog-domain` spec），却拆成两个微服务。comment 发评论前 Dubbo 调 article 校验文章存在，article 详情 Dubbo 调 comment 聚合评论数，**双向 RPC 频繁调用**，评论数联动只能靠跨服务 + 补偿，一致性与复杂度双高。且两者代码合计仅 ~3400 行，拆分的独立伸缩/演化收益为零，只增加部署、调试、运维成本。

2. **system 职责超载**：system 定位为「RBAC 核心」，实际承载 user/role/menu + chat(私信 887 行) + file + monitor + notice + follow 等大量模块，代码 12269 行，已偏离单一职责。其中**私信（chat）模块**本质是博客域「用户间互动」，与文章/评论/点赞收藏同属社区互动域，应归并到博客业务域。

本次变更将 `spring-cloud-article` + `spring-cloud-comment` 合并为 `spring-cloud-blog`，并把 `spring-cloud-system` 的私信模块迁移至 `spring-cloud-blog`，后端业务服务从 3 个收敛为 2 个（system / blog），边界更清晰：**system = 平台能力（RBAC/文件/监控/通知），blog = 博客业务域（文章/评论/私信）**。

## What Changes

- **后端服务合并**：
  - 新建 `spring-cloud-blog`（HTTP 8093 / Dubbo 20893 / XXL-JOB 10011），顶级包 `com.xytang.blog`，下分 `article` / `comment` / `chat` 子包
  - 删除 `spring-cloud-article`、`spring-cloud-comment` 两个模块（目录、聚合 POM、Nacos 配置、网关路由同步移除）
  - **双数据源**：blog 用 dynamic-datasource 同时连接 MySQL `sca_system`（文章/分类/标签/互动/私信）+ PostgreSQL `sca_comment`（评论），评论相关 Mapper/Service 用 `@DS("comment")` 标注
  - **跨库一致性**：评论数联动（写 PG 评论 + 更新 MySQL 文章 `comment_count`）改为应用层方案——评论数走 Redis 计数 + 定时回写 MySQL，避免跨库事务（与阅读量计数模式一致）
- **RPC 契约调整**：删除 `ArticleRpcService` / `CommentRpcService`（合并后变本地调用），`spring-cloud-common-dubbo` 仅保留 `UserRpcService`（blog 调 system 取用户信息）
- **私信迁移**：`com.xytang.system.chat` 整包迁入 `com.xytang.blog.chat`，接口路径由 `/api/system/chats/**` 改为 `/api/blog/chats/**`，WebSocket `/ws/chat` 转发目标由 system 改为 blog
- **ES 与 XXL-JOB**：blog 管理文章索引 `blog_article` + 评论索引 `blog_comment`；XXL-JOB 执行器合并为 `sca-blog`（10011）
- **网关路由**：`/api/articles/**`、`/api/comments/**` 转发目标改 `lb://spring-cloud-blog`，新增 `/api/blog/**` 路由，`/ws/chat` 转发目标改 blog
- **Nacos 配置**：删除 `spring-cloud-article*.yaml` / `spring-cloud-comment*.yaml`，新增 `spring-cloud-blog*.yaml`；同步更新 `script/sql/mysql/03-nacos-config.sql` 快照
- **前端对齐**：`packages/api/src/services/chat.ts` 路径改 `/api/blog/chats/**`；`article.ts` / `comment.ts` 路径不变（网关转发）；`Chats.vue` 及其菜单/路由指向新路径

## Capabilities

### New Capabilities

- `blog-service-consolidation`: 博客服务合并能力面，定义 `spring-cloud-blog` 的服务结构、双数据源归属、跨库一致性策略、RPC/ES/XXL-JOB 收敛后的契约
- `chat-migration`: 私信模块迁移能力面，定义私信接口路径、WebSocket 端点、前端消费方在服务迁移后的契约

### Modified Capabilities

- `project-structure`: 后端业务服务由 3 个收敛为 2 个（`spring-cloud-system` / `spring-cloud-blog`），端口分配表、服务职责边界、模块清单同步更新
- `dubbo-rpc`: 移除 article↔comment 双向 RPC 契约，仅保留 `UserRpcService`
- `blog-domain`: 博客域能力归属服务由 article/comment 变更为统一由 blog 承载（行为规格不变）
- `comment-postgres` / `comment-pg-datasource`: 评论 PG 数据源由独立 comment 服务承载改为 blog 服务多数据源之一
- `es-fulltext-search`: 文章/评论索引统一由 blog 服务初始化与同步
- `xxl-job-integration`: 执行器由 sca-article/sca-comment 合并为 sca-blog

## Impact

- **后端结构**：`spring-cloud-alibaba/spring-cloud-services/`（删 article/comment、增 blog）、`spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-dubbo/`（删 article/comment RPC 契约）、父 POM 与聚合 POM、`spring-cloud-system`（迁出 chat 包）
- **后端配置**：`3 个服务 application.yml`、Nacos 配置快照 `script/sql/mysql/03-nacos-config.sql`、网关 `spring-cloud-gateway/application.yml` 无关、网关路由在 Nacos `spring-cloud-gateway.yaml`
- **数据库**：MySQL `sca_system`（文章/互动/私信表不变）、PostgreSQL `sca_comment`（评论表不变）、ES（索引不变）；Flyway 历史表 `flyway_schema_history_blog` 取代 article/comment 两份
- **前端**：`vue-web-ui/packages/api/src/services/{article,comment,chat}.ts`、`vue-web-ui/src/views/Chats.vue`、菜单/路由配置
- **Docs**：仓库根、`spring-cloud-alibaba`、`spring-cloud-services`、`spring-cloud-system`、`spring-cloud-article`、`spring-cloud-comment` 的 CLAUDE.md 及端口分配表

## Non-goals

- 不将私信独立为 `spring-cloud-chat` 服务（学习项目 4 个后端服务已足够，避免再次过度拆分）
- 不迁移评论库到 MySQL、不迁移文章库到 PG（保持 MySQL 文章/私信 + PG 评论的存储布局）
- 不处理 system 中 file/monitor/notice/follow 等其他模块的迁移/裁剪（仅移动私信，其余留待后续独立变更）
- 不引入消息队列（跨库一致性用 Redis 计数 + 异步回写，不引入 RocketMQ/Kafka）
- 不引入 Seata 分布式事务（评论数联动用应用层方案，无跨服务事务诉求）