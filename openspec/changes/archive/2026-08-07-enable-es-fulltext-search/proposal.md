## Why

Elasticsearch 基础设施（8.19.19 + ik 分词）已在 docker-compose 就绪，但后端代码从未接入：各服务 pom 无任何 ES 依赖、无索引定义、无数据同步，文章与评论数据从未进 ES；前端 `Search.vue` 是占位页（"全文搜索功能开发中"）。本次把 ES 真正接入 article/comment 服务，实现文章+评论全文检索与真实搜索页。

## What Changes

- `spring-cloud-article`、`spring-cloud-comment` 接入 Spring Data Elasticsearch 客户端（版本由 Spring Boot BOM 管理，实现前用 context7 核实与服务器 8.19.19 兼容），启动时幂等创建 `blog_article` / `blog_comment` 索引（ik_max_word 分词）。
- 数据同步：全量灌入（启动开关 `app.es.full-sync-on-start` + 手动管理端点触发）+ 写库后增量双写（文章/评论 create/update/delete 及审核通过的同步点），ES 写失败落本地消息表 `es_sync_task` 兜底。
- `es_sync_task` 表：article 服务在 MySQL `sca_system` 建（MySQL 方言）、comment 服务在 PG `sca_comment` 建（PG 方言），各服务各建一张。
- 搜索接口：`GET /api/article/articles/search`（文章，走现有网关 `/api/article/**`）、`GET /api/comments/search`（评论，走现有网关 `/api/comments/**`），返回关键词高亮片段；文章搜索匿名可访问。
- 前端 `Search.vue` 由占位改为真实搜索页（仅文章搜索：高亮展示 + 分页 + 空态），`NavBar.vue` 搜索跳转保持不变。
- Nacos 配置快照 `script/sql/mysql/03-nacos-config.sql` 为 article/comment 增加 `spring.elasticsearch.*`；`script/CLAUDE.md` 补齐 `ELASTIC_PASSWORD`/`ES_PASSWORD` 变量说明。

## Capabilities

### New Capabilities

- `es-fulltext-search`: 服务端 ES 全文检索接入（索引映射与 ik 分词、全量+增量数据同步、`es_sync_task` 兜底表、搜索接口契约与高亮）与前端搜索页行为（关键字高亮、分页、空态）。

### Modified Capabilities

（无。`blog-domain` 的"全文搜索"为长期目标需求，本次以新增 `es-fulltext-search` 技术能力落地，不改动其需求文本。）

## Non-goals

- 搜索建议 / 前缀自动补全（`blog-domain` 长期需求，本次不实现）。
- TASK-02 的 XXL-JOB 增量补偿任务（本 change 只负责写入侧与建表，消费侧由 TASK-02 承接）。
- 自定义 ik 词库维护。
- 前端评论搜索展示（搜索页仅文章；评论搜索接口后端提供，供后续扩展）。
- 阅读量回写、点赞/收藏计数等既有逻辑改造。

## Impact

- 后端：`spring-cloud-article`、`spring-cloud-comment` 的 pom.xml（新增 `spring-boot-starter-data-elasticsearch`）、新增 `es/` 包（索引映射、同步服务、搜索服务）、Controller 新增 search 端点、Flyway/PG 迁移新增 `es_sync_task` 表、`SaTokenConfig` 放行评论搜索；父 POM 不新增版本（BOM 管理）。
- 前端：`vue-web-ui/src/views/Search.vue`、`vue-web-ui/src/components/NavBar.vue`（确认不变）、`vue-web-ui/packages/api/src/services/`（新增 search 模块）、`vue-web-ui/packages/types/src/`（新增搜索命中类型）、`vue-web-ui/packages/utils/src/`（新增 XSS 转义/高亮工具）。
- 配置与文档：`script/sql/mysql/03-nacos-config.sql`、`script/CLAUDE.md`、article/comment 服务 CLAUDE.md 技术栈表。
- 契约：`es_sync_task` 表结构与 TASK-02 对齐（见 `todolist/00-总览` §4.1）。