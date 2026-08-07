## Context

现状（见 proposal.md - Why）：ES 容器（8.19.19 + ik）就绪但后端零接入。关键约束：

- 数据源分离：article 服务连 MySQL `sca_system`（Flyway 未启用，迁移脚本手动执行）；comment 服务连 PG `sca_comment`（Flyway 已启用自动迁移）。
- 网关路由：`/api/article/**` → spring-cloud-article、`/api/comments/**` → spring-cloud-comment（StripPrefix=2），前端文章调用 `/api/article/articles/...`。
- Sa-Token：article 已放行 `GET /articles/**`；comment 仅放行 `GET /articles/**`，需为 `/search` 补白名单。
- 实体：`Article`（t_article，含 column_id，**无分类/标签字段**）、`Comment`（t_comment，含 article_title 冗余）。文章 status=3 已发布、评论 status=2 已审核。
- 已确认决策：es_sync_task 两服务各建一张；搜索路径遵循现有网关约定；前端仅文章搜索；全量同步=启动开关+手动端点。

数据流总览：

```
文章/评论写库(事务) ─提交后─> ES 增量同步 save/delete
                                   │ 失败
                                   ▼
                              es_sync_task (pending) ──> TASK-02 XXL-JOB 补偿
                                   ▲
启动开关 / 手动端点 ──> 全量同步 ──┘ (分页拉库 → bulk 灌入)

GET /api/article/articles/search ──> 文章索引(blog_article) ──> 高亮命中
GET /api/comments/search      ──> 评论索引(blog_comment) ──> 高亮命中
```

## Goals / Non-Goals

**Goals:**

- article/comment 服务接入 ES：启动建索引（ik 分词）、全量+增量同步、es_sync_task 兜底、搜索接口与高亮。
- 前端 `Search.vue` 真实化（仅文章搜索：高亮 + 分页 + 空态），复用现有 `NavBar.vue` 跳转。
- 配置经 Nacos 注入并同步快照，凭据环境变量外置。

**Non-Goals:**

- 不新增服务、不改网关路由、不改块级现有 CRUD 逻辑（只在事务提交后追加同步点）。
- 搜索建议/前缀补全、ik 自定义词库、TASK-02 的 XXL-JOB 补偿任务、前端评论搜索。

## Decisions

### D1. ES 客户端：Spring Data Elasticsearch（BOM 管理版本）

采用 `spring-boot-starter-data-elasticsearch`，版本由 Spring Boot 3.5.0 BOM 管理，不在子模块写 `<version>`。已从本地 `spring-boot-dependencies-3.5.0.pom` 确认：`elasticsearch-client.version=8.18.1`、`spring-data-elasticsearch 5.5.0`。

- **替代方案**：`elasticsearch-java` 原生 `ElasticsearchClient`（更底层、可控性高，但需手写文档映射、建索引与高亮解析）。作为学习项目，Spring Data 的 `@Document`/`ElasticsearchRepository` 更省样板代码，且本项目"版本统一 BOM 管理"红线天然满足。
- **兼容性**：client 8.18.1 对服务器 8.19.19 为同 major（8）、client minor 仅落后 1，Elasticsearch 官方保证 major 内向后兼容。**实施步骤0 仍须用 context7/官方兼容矩阵最终核实**；若确认不兼容，在父 POM `<properties>` 覆盖 `elasticsearch-client.version`（走"版本统一父 POM"红线）。

### D2. 索引模型：对齐实际实体，不引入不存在的分类/标签字段

索引实体字段以 `Article`/`Comment` 实体为准（task 文档假设的 `categorySlug`/`tagSlugs` 在本项目实际实体中不存在，已修正为 `columnId`）：

- `blog_article`：id、title(text·ik)、summary(text·ik)、content（来自 contentMd·ik）、authorId、columnId、status、views/likes/favorites/comments、publishTime。
- `blog_comment`：id、articleId、articleTitle(keyword)、userId、nickname(keyword)、content(text·ik)、status、createTime。

启动时用 `ApplicationRunner` + `indices.exists` 幂等建索引（`@Document(indexName=)` + 显式 ik 映射）。

### D3. 同步：全量（开关+手动端点）+ 增量双写（事务后）+ es_sync_task 兜底

- **全量** `ESFullSyncService`：分页拉取 `t_article(status=3)` / `t_comment(status=2)` → bulk 写入（按 id 覆盖，幂等）。触发：`ApplicationRunner`（读开关 `app.es.full-sync-on-start`，默认 true）+ 手动管理端点 `POST /api/article/articles/es-sync`、`POST /api/comments/es-sync`（`@SaCheckLogin`）。
- **增量**：在 `ArticleServiceImpl`/`CommentServiceImpl` 的 create/update/delete/audit 事务方法**提交后**调用 ES `save`/`delete`。**禁止在事务内调 ES**（避免 ES 慢拖长事务；写库与索引最终一致，失败由兜底表接管）。
  - 文章：create(status=3)→入索引；update 状态流转（→3 入、→非3 出）；audit 通过→入、驳回→出；delete→出。
  - 评论：审核通过（status→2）→入索引；驳回/删除→出。
- **兜底表**：ES 写失败且重试仍失败时插 `es_sync_task`（biz_type/biz_id/action/sync_status=0/retry_count/last_error）。article 在 MySQL `sca_system` 建（手动执行迁移脚本，MySQL 方言）；comment 在 PG `sca_comment` 建（Flyway 迁移，PG 方言）。两表结构对齐共享契约（`todolist/00-总览` §4.1），comment 侧将 MySQL 语法转 PG 方言。

### D4. 搜索接口：复用现有 Controller 与网关联约

- 文章：`ArticleController` 增加 `@GetMapping("/search")` → 下游 `/articles/search`，前端调用 `/api/article/articles/search`；article 的 Sa-Token 已放行 `GET /articles/**`，匿名可用。
- 评论：`CommentController` 增加 `@GetMapping("/search")` → 下游 `/search`，前端调用 `/api/comments/search`；**需在 comment 的 `SaTokenConfig` 白名单补 `GET /search`**。
- 高亮：ES `highlight` 配置 `<em>` 包裹命中词，返回 `PageResult<SearchHitVO>`（文章：id/title/summary 高亮/authorId/publishTime/views；评论：id/articleId/articleTitle/nickname/content 高亮/createTime）。前端对高亮片段先转义再替换 `<em>`。

### D5. 配置：Nacos 注入 `spring.elasticsearch.*`

Boot 自动装配属性为 `spring.elasticsearch.uris/username/password`（context7 已确认，非 `spring.data.elasticsearch.*`）：

```yaml
spring:
  elasticsearch:
    uris: ${ES_URI:http://127.0.0.1:9200}
    username: ${ES_USERNAME:elastic}
    password: ${ES_PASSWORD:}
```

写入 `script/sql/mysql/03-nacos-config.sql` 的 article/comment 服务级配置；`script/CLAUDE.md` 补 `ES_PASSWORD` 变量说明。密码默认空串连不上，必须环境变量注入。

### D6. 前端：Search.vue + utils 新增 XSS 高亮工具

- `packages/utils` 新增 `escapeHtml()`（HTML 实体转义）与高亮渲染辅助（先转义原文，再替换 `<em>` 为高亮样式），**禁止直接 `v-html` 未转义原文**。
- `packages/types` 新增 `ArticleSearchHit`/`CommentSearchHit`（ID 均为 `string`）。
- `packages/api` 新增 `services/search.ts`（`searchArticles`）；`CommentSearchHit` 类型一并声明供后续扩展。
- `Search.vue`：`route.query.q` 读取关键字 → `watch` 变化重新请求 → 命中列表（标题可点击跳详情、摘要高亮）+ `n-pagination` + `n-empty`。

## Risks / Trade-offs

- **ES client 8.18.1 ↔ server 8.19.19 minor 差** → ES 官方 major 内向后兼容；实施步骤0 用 context7/官方矩阵最终核实；若异常，父 POM 覆盖 `elasticsearch-client.version`。
- **双写一致性（写库成功、ES 失败）** → 本地消息表兜底 + TASK-02 补偿，接受最终一致；不追求强一致。
- **注释要求高**：本项目是学习项目，要求代码详细注释 → 所有 ES 类/方法/同步点写清 WHY。
- **搜索接口暴露未发布内容** → 索引只灌 status=3/2 数据，索引字段不含草稿内容；搜索接口只查已入索引数据。
- **XSS：高亮片段含 `<script>`** → 前端先转义再替换 `<em>`，禁止直接渲染原文。
- **comment 的 es_sync_task 在 PG** → TASK-02 需在 comment 侧建 PG 方言补偿任务（对齐共享契约）。

## Migration Plan

1. **步骤0 前置确认**：`docker compose ps` 全 healthy；`.env` 有 `ELASTIC_PASSWORD`（已确认 `Elastic-2026-Dev`）；curl ES `_cluster/health` 为 yellow/green；`_cat/plugins` 含 `analysis-ik`；context7/官方矩阵核实 client 8.18.1 ↔ server 8.19.19。
2. **后端**：article/comment pom 加 `spring-boot-starter-data-elasticsearch` → 索引实体+映射+建索引 → 全量同步服务+手动端点 → 增量双写接入点 → search Controller + comment 白名单 → `es_sync_task` 迁移脚本（MySQL + PG） → Nacos 快照 + script/CLAUDE.md。
3. **前端**：utils XSS 工具 → types 搜索命中类型 → api search 模块 → Search.vue 真实化。
4. **验证**：`curl .../_cat/indices | grep blog_`、`_analyze` ik 中文词元、`_count>0`、`/api/article/articles/search?keyword=` 高亮命中、前端 `/search?q=` XSS 安全 + 分页。
5. **回滚**：移除 ES 依赖 + 同步/搜索代码 + Nacos ES 配置，保留 `es_sync_task` 表（TASK-02 未依赖则一并停用）；ES 数据可随时重建（删索引重灌）。

## Open Questions

无（关键决策已与用户确认：两库各建兜底表、跳过分类/标签索引字段、前端仅文章搜索、全量同步触发方式）。