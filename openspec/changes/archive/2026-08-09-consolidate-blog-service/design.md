# Design — consolidate-blog-service

## 1. 目标架构

```
前端 (5173)
   │
   ├── HTTP /api/** ─────────────┐
   └── WS /ws/** ────────────────┤
                                 ▼
                        spring-cloud-gateway (8080)
        ┌──────────────────────┬──┴──┬──────────────────────┐
        │ lb:ws                │ lb  │ lb                   │
        ▼                      ▼     ▼                      ▼
   /ws/chat           spring-cloud-auth   ┌────── spring-cloud-system (8082) ──────┐
   /ws/monitor        (8081)              │ 平台能力：user/role/menu(RBAC)         │
   /ws/monitor-ws                          │ file(MinIO) / monitor / notice / dict │
                                           └──────────────┬────────────────────────┘
                                                          │ Dubbo UserRpcService
                                                          ▼
                              ┌────────── spring-cloud-blog (8093) ──────────┐
                              │ 博客业务域                                   │
                              │  article : 文章/分类/标签/互动/阅读量 → MySQL │
                              │  comment : 评论/审核/敏感词       → PostgreSQL│
                              │  chat    : 私信(WS /ws/chat)     → MySQL     │
                              │  ES      : blog_article + blog_comment       │
                              │  XXL-JOB : sca-blog 执行器(10011)            │
                              └──────────────────────────────────────────────┘
```

后端从 5 服务收敛为 4 服务（gateway / auth / system / blog），业务服务从 3 个收敛为 2 个。

## 2. 服务结构与包名

新建 `spring-cloud-blog`，顶级包 `com.xytang.blog`，保留原业务子包以减少搬移 diff：

```
spring-cloud-blog/
├── pom.xml
└── src/main/java/com/xytang/blog/
    ├── SpringCloudBlogApplication.java   （@EnableDubbo、@MapperScan 双包）
    ├── article/    ← 原 com.xytang.article 整包搬入（实体/服务/控制器/ES/Job）
    ├── comment/    ← 原 com.xytang.comment 整包搬入
    ├── chat/       ← 原 com.xytang.system.chat.* + ChatController/ChatService/ChatMessage 等
    └── config/     ← 双数据源、夹整合配置
```

> 包名保留 `article`/`comment`/`chat` 子包，而非全部打平到 `com.xytang.blog`，原因：三个业务模块已有稳定的类名与 Mapper，保留子包可最大化复用现有 `@MapperScan("com.xytang.blog.**.mapper")` 与 Spring 组件扫描，减少重命名风险。

## 3. 双数据源（dynamic-datasource）

### 3.1 决策

| 方案 | 说明 | 结论 |
|------|------|------|
| dynamic-datasource `@DS` 多数据源 | blog 内配置 master(MySQL) + comment(PG)，评论 Mapper `@DS("comment")` | ✅ 采用 |
| 拆分两个 SqlSessionFactory 手动管理 | 配置繁琐、易错 | ❌ |
| blog 只连一个库，评论库经 RPC 存取 | 保留跨服务调用，违背合并初衷 | ❌ |

### 3.2 配置形态

```yaml
# spring-cloud-blog.yaml（Nacos）
spring:
  datasource:
    dynamic:
      primary: master                      # 默认 MySQL sca_system
      datasource:
        master:
          url: jdbc:mysql://.../sca_system
          driver-class-name: com.mysql.cj.jdbc.Driver
        comment:
          url: jdbc:postgresql://.../sca_comment
          driver-class-name: org.postgresql.Driver
```

- `spring-cloud-common-mybatis` 已集成 dynamic-datasource，blog 依赖 `spring-cloud-common-mybatis` + `mysql-connector-j` + `postgresql` 驱动即可
- 评论 Mapper/Service 标注 `@DS("comment")`；`@MapperScan` 需覆盖 `com.xytang.blog.*.mapper`

### 3.3 关键约束

- **跨库禁止本地事务**：`@Transactional` 只对单数据源生效。跨库操作（评论 + 文章评论数）不依赖声明式事务，走 §4 的 Redis 计数方案
- **Flyway 双方言**：article/comment 原各自一套 Flyway（MySQL 方言 / PG 方言 + 独立 `flyway_schema_history_*` 表），合并后需按数据源分别配置。**决策：MySQL 迁移脚本由 blog 服务管理，历史表 `flyway_schema_history_blog`；PG 评论表已由 `spring-cloud-comment` 的 Flyway 建表，合并后由 blog 继续管理，PG 侧历史表沿用 `flyway_schema_history_comment`（避免新表名导致已执行迁移被重放）**。两套 Flyway 的 `locations`/`table` 按数据源隔离，防止 SQL 方言串库（实现细节在 tasks 中确认，tasks 1.2.2 管 MySQL 侧、1.3.3 管 PG 侧）

## 4. 跨库一致性：评论数计数（核心决策）

### 4.1 问题

发评论写 PG `t_comment`，同时文章 `t_article.comment_count` 在 MySQL，跨库无法本地事务。合并前靠 Dubbo + 最终一致，合并后需新的应用层方案。

### 4.2 方案对比

| 方案 | 一致性 | 复杂度 | 说明 |
|------|--------|--------|------|
| `@DSTransactional` | 弱（非真分布式事务） | 中 | dynamic-datasource 的本地事务模拟，多库回滚不可靠，学习价值低 |
| Seata AT 分布式事务 | 强 | 高 | 引入 Seata 组件，超出本次范围 |
| **Redis 计数 + 异步回写（✅ 采用）** | 最终一致 | 低 | 发评论 → Redis `INCR(blog:comment:count:{articleId})`；文章详情实时读 Redis；定时回写 MySQL 并清零。与 article 既有阅读量计数模式完全一致 |

### 4.3 计数规则

- 评论 `INSERT`（PENDING）→ 不计数；审核 **APPROVED** → `INCR`；**REJECTED/DELETED** → `DECR`（若已计数）
- 文章详情/列表展示评论数：优先读 Redis，miss 时读 MySQL `comment_count` 并回填缓存
- 回写：XXL-JOB 定时任务扫描 Redis 计数差异，批量 `UPDATE t_article SET comment_count = comment_count + delta`，成功后 `DEL` 对应 key
- 与阅读量回写 `ViewCountFlushJob` 同节奏复用，避免新增表

> 该方案与 `blog-domain` spec「文章评论数 +1」行为一致，且天然幂等（Redis 计数 + 回写基于 delta）。评论数最终一致可接受（与阅读量、点赞数展示同级别）。

## 5. RPC 契约收敛

| 现状 | 变更后 |
|------|--------|
| `ArticleRpcService.existsById`（comment→article） | 删除，变 blog 内本地校验 |
| `CommentRpcService.countByArticleId`（article→comment） | 删除，评论数走 §4 Redis 计数 |
| `UserRpcService`（各服务→system） | **保留**，blog 调 system 取用户信息/角色 |

- 删除 `spring-cloud-common-dubbo` 中 ArticleRpcService、CommentRpcService 接口及 DTO
- 保留 UserRpcService；`common-satoken` 的 StpInterface 依赖 UserRpcService 不变
- blog 的 Dubbo 只作为 **consumer**（调 system），不再暴露 provider；`@EnableDubbo` 保留以支持 @DubboReference

## 6. 接口路径与网关路由

### 6.1 网关路由（Nacos spring-cloud-gateway.yaml）

| 路由 | 变更前 | 变更后 |
|------|--------|--------|
| `/api/articles/**` | lb://spring-cloud-article | lb://**spring-cloud-blog** |
| `/api/comments/**` | lb://spring-cloud-comment | lb://**spring-cloud-blog** |
| `/api/system/chats/**` | lb://spring-cloud-system | lb://**spring-cloud-blog**（路径前缀改 `/api/blog/chats/**`，见下） |
| `/ws/chat` | lb:ws://spring-cloud-system | lb:ws://**spring-cloud-blog** |

### 6.2 私信接口路径决策

| 方案 | 说明 | 结论 |
|------|------|------|
| 保留 `/api/system/chats/**` | 路径语义与归属服务不符，长期误导 | ❌ |
| **改为 `/api/blog/chats/**`（✅ 采用）** | RESTful 资源前缀与归属服务对齐 | ✅ |

- 后端 `ChatController` 变为 `@RequestMapping("/chats")`，网关增加 `/api/blog/**` → blog 路由（StripPrefix=2）
- 前端 `services/chat.ts` 的 base 路径同步改

## 7. WebSocket 与前端对齐

- `/ws/chat` 端点随 chat 包迁到 blog，`ChatWebSocketConfig` 不变（端点路径、token 鉴权不变），仅转发目标改
- 前端 `useWebSocket('/ws/chat?token=')` 无需改动（网关地址不变）
- `vue-web-ui/packages/api/src/services/chat.ts`：`/api/system/chats/**` → `/api/blog/chats/**`
- `Chats.vue`、菜单、路由中私信入口指向新 API 路径

## 8. ES / XXL-JOB / 端口

| 项 | 变更前 | 变更后 |
|----|--------|--------|
| ES 索引 | blog_article(article) / blog_comment(comment) | blog 服务统一管理两个索引（互不冲突，两个 DataSource 两个 Client 共用） |
| XXL-JOB 执行器 | sca-article(10011) + sca-comment(10012) | **sca-blog(10011)**，job 合并（ES 增量同步/阅读量回写/浏览历史清理/评论ES同步/日志归档） |
| HTTP/Dubbo 端口 | article 8093/20893、comment 8094/20894 | blog 8093/20893（沿用 article 端口） |

## 9. Nacos 配置整合

```
删除：spring-cloud-article.yaml / spring-cloud-article-dev.yaml
      spring-cloud-comment.yaml / spring-cloud-comment-dev.yaml
新增：spring-cloud-blog.yaml  （双数据源/ES/XXL-JOB/Dubbo consumer）
      spring-cloud-blog-dev.yaml
修改：spring-cloud-gateway.yaml（路由表）
```
同步更新 `script/sql/mysql/03-nacos-config.sql` 快照（项目「配置单一数据源」约束），并清理 `spring.env` 中注释提到的 5 服务 → 4 服务。

## 10. 迁移策略（Phase 1-3）

> 分阶段实施，每阶段可独立编译/启动验证，避免一次性大爆炸。

- **Phase 1：article + comment → blog（纯后端合并）**
  1. 新建 blog 模块，搬入 article/comment 代码，双数据源配置
  2. 删除 ArticleRpcService/CommentRpcService，评论数改 Redis 计数
  3. 网关路由、Nacos 配置、XXL-JOB、ES 索引合并
  4. 验收：blog 启动，文章/评论接口经网关可用，评论数正确
- **Phase 2：私信迁入 blog**
  1. chat 包搬入 blog，ChatController 路径 /api/blog/chats/**
  2. 网关 /api/blog/** + /ws/chat 转发改 blog
  3. 前端 chat.ts / Chats.vue 路径对齐
  4. 验收：私信收发、未读数、WS 推送正常
- **Phase 3：清理与文档**
  1. 删除 article/comment 残留目录与 Nacos 配置
  2. CLAUDE.md / 端口分配表 / 技术栈映射表 / project-structure spec 同步
  3. 全量编译 + checkstyle + 前端 typecheck/lint 通过

## 11. 风险与缓解

| 风险 | 影响 | 缓解 |
|------|------|------|
| 双数据源配置错误导致评论接口 500 | 高 | 分阶段实施，Phase 1 先跑通双数据源；`@DS("comment")` 标注逐一核对 |
| 跨库事务认知偏差（误用 @Transactional） | 高 | design §4 已明确评论数走 Redis 计数，禁用跨库声明式事务，code review 把关 |
| Flyway 双方言串库 | 高 | MySQL/PG 迁移脚本按数据源隔离，历史表命名区分，tasks 中明确验证命令 |
| 前端 API 路径遗漏 | 中 | Phase 2 同步改 chat.ts，Grep 全量检索 `/api/system/chats` 引用 |
| Nacos 快照与运行时配置漂移 | 中 | 改配置后同步更新 03-nacos-config.sql，启动前核对 sca-dev 命名空间 |