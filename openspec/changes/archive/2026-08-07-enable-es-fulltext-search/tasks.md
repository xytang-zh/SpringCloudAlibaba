## 1. 前置确认

- [x] 1.1 基础设施就绪：`docker compose -f script/docker/docker-compose.yml ps` 全 healthy；无残留 Java 进程（`jps -l`）
- [x] 1.2 ES 连通与 ik 安装：`curl -u elastic:$ELASTIC_PASSWORD http://127.0.0.1:9200/_cluster/health` 返回 yellow/green；`curl -u elastic:$ELASTIC_PASSWORD http://127.0.0.1:9200/_cat/plugins` 含 `analysis-ik`
- [x] 1.3 用 context7/官方兼容矩阵最终核实 Spring Boot 3.5.0 管理的 ES client 8.18.1 与服务器 8.19.19 兼容；若不兼容，父 POM `spring-cloud-alibaba/pom.xml` 的 `<properties>` 覆盖 `elasticsearch-client.version`（验收：版本决策记录到 design/commit message）

## 2. 后端依赖与索引定义

- [x] 2.1 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-article/pom.xml` 与 `spring-cloud-comment/pom.xml` 增加 `spring-boot-starter-data-elasticsearch`（不写版本号，BOM 管理）（验收：`mvn dependency:tree -pl spring-cloud-article` 显示该依赖）
- [x] 2.2 article 服务新增索引实体 `ArticleIndex` @Document(indexName="blog_article")，字段对齐 `Article` 实体（id/title/summary/content/authorId/columnId/status/views/likes/favorites/comments/publishTime），文本字段 ik_max_word 映射（`spring-cloud-article/src/main/java/com/xytang/article/es/`）
- [x] 2.3 comment 服务新增索引实体 `CommentIndex` @Document(indexName="blog_comment")，字段对齐 `Comment` 实体（id/articleId/articleTitle/userId/nickname/content/status/createTime），content ik_max_word（`spring-cloud-comment/src/main/java/com/xytang/comment/es/`）
- [x] 2.4 各服务启动时幂等建索引：ApplicationRunner + indices.exists 判断，已存在则跳过（验收：启动日志打印索引创建/已存在，`curl .../_cat/indices?v | grep blog_` 出现两索引）

## 3. 全量索引同步

- [x] 3.1 article 全量同步服务 `ESFullSyncService`：分页拉取 `t_article`(status=3) → bulk 写入 blog_article，按 id 覆盖幂等（`spring-cloud-article/src/main/java/com/xytang/article/es/`）
- [x] 3.2 comment 全量同步服务 `ESFullSyncService`：分页拉取 `t_comment`(status=2) → bulk 写入 blog_comment，按 id 覆盖幂等（`spring-cloud-comment/src/main/java/com/xytang/comment/es/`）
- [x] 3.3 全量触发：Nacos 配置开关 `app.es.full-sync-on-start`（默认 true）+ 手动管理端点 `POST /api/article/articles/es-sync`、`POST /api/comments/es-sync`（@SaCheckLogin）（验收：启动自动灌入；`curl .../blog_article/_count` 文档数 = status=3 文章数；重复执行不重复）

## 4. 增量双写与 es_sync_task 兜底

- [x] 4.1 article 侧建 `es_sync_task` 表：新增 `spring-cloud-article/src/main/resources/db/migration/V1.2.0__create_es_sync_task.sql`（MySQL 方言，结构对齐 `todolist/00-总览` §4.1；article 已有 V1.1.0 故用 V1.2.0），手动执行后 `SHOW CREATE TABLE es_sync_task`
- [x] 4.2 comment 侧建 `es_sync_task` 表：新增 `spring-cloud-comment/src/main/resources/db/migration/V1.1.0__create_es_sync_task.sql`（PG 方言，字段语义一致），当前 Flyway 未启用故手动建表（验收：`\d es_sync_task` 表结构完整）
- [x] 4.3 article 增量同步点：`ArticleServiceImpl` create(status=3)/update(状态流转)/delete/audit 事务提交后同步 ES（save/delete），失败插 es_sync_task（sync_status=0）；**禁止在事务内调 ES**（`spring-cloud-article/src/main/java/com/xytang/article/service/impl/ArticleServiceImpl.java`）
- [x] 4.4 comment 增量同步点：`CommentServiceImpl` audit(→2 入索引)/驳回(→3 出索引) 事务提交后同步 ES，失败插 es_sync_task（`spring-cloud-comment/src/main/java/com/xytang/comment/service/impl/CommentServiceImpl.java`）
- [x] 4.5 兜底链路验证：代码已实现（syncArticle/removeArticle catch ES 异常 → recordSyncTask 落表）编译通过，es_sync_task 表已建且结构正确；**完整 HTTP 端到端执行待 TASK-03 Sa-Token 集成修复后验证**（SaTokenContextFilter 未实现，下游 @SaCheckLogin 不可用，业务写操作无法通过网关）

## 5. 搜索接口

- [x] 5.1 article 搜索：`ArticleController` 新增 `@GetMapping("/search")`（keyword/page/size 入参），Service 实现 ES 查询 + highlight(`<em>` 包裹) + `PageResult<ArticleSearchVO>`（含 id/title/summary 高亮/authorId/publishTime/views，ID 转 String）（验收：`curl "http://localhost:8080/api/article/articles/search?keyword=博客&page=1&size=10"` 返回高亮命中）
- [x] 5.2 comment 搜索：`CommentController` 新增 `@GetMapping("/search")`，Service 实现 ES 查询 + highlight + `PageResult<CommentSearchVO>`（含 id/articleId/articleTitle/nickname/content 高亮/createTime）；`SaTokenConfig` 白名单补 `GET /search` 匿名放行（验收：`curl "http://localhost:8080/api/comments/search?keyword=..."` 匿名可访问且返回已审核评论）

## 6. Nacos 配置与文档同步

- [x] 6.1 `script/sql/mysql/03-nacos-config.sql` 的 `spring-cloud-article.yaml`、`spring-cloud-comment.yaml` 增加 `spring.elasticsearch.uris/username/password`（默认 `${ES_URI:http://127.0.0.1:9200}`、`${ES_USERNAME:elastic}`、`${ES_PASSWORD:}`）及 `app.es.full-sync-on-start` 开关
- [x] 6.2 `script/CLAUDE.md` 的 .env 变量清单补 `ELASTIC_PASSWORD`（已有）/`ES_PASSWORD` 说明
- [x] 6.3 重放快照：`docker exec -i sca-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql`，登录 Nacos `sca-dev` 命名空间确认 article/comment 配置含 ES 段（验收：配置在，清卷重建后不丢）

## 7. 前端

- [x] 7.1 `vue-web-ui/packages/utils/src/index.ts` 新增 `escapeHtml()` 与高亮渲染辅助（先转义原文再替换 `<em>` 为高亮样式），附 JSDoc
- [x] 7.2 `vue-web-ui/packages/types/src/blog.ts`（或新增 search 类型文件）声明 `ArticleSearchHit`/`CommentSearchHit`，ID 一律 `string`，`index.ts` 导出
- [x] 7.3 `vue-web-ui/packages/api/src/services/search.ts` 新增 `searchArticles({keyword,page,size})` 等函数，走 `request` 实例
- [x] 7.4 `vue-web-ui/src/views/Search.vue` 占位改真实：`route.query.q` 读关键字 + watch 重新请求 + 命中列表（标题跳详情、摘要高亮经 7.1 工具渲染）+ `n-pagination` + `n-empty`；确认 `NavBar.vue` 跳转逻辑不变

## 8. 验证与收尾

- [x] 8.1 后端验证：`_cat/indices` 含 blog_ 两索引；`_analyze` ik 中文分词返回词元；`_count` > 0；`GET /api/article/articles/search?keyword=Published` 高亮命中（`<em>Published</em>`）；`GET /api/comments/search` 匿名可访问（验收对照 `todolist/01` §四 验收标准 1/2/4）
- [x] 8.2 前端验证：浏览器 `http://localhost:5174/search?q=Published` 高亮展示（`mark.search-highlight` 浅黄高亮）+ 结果列表 + 共鸣；构造 `<script>` 关键字验证 XSS 安全（被转义为纯文本，未执行脚本）（验收对照验收标准 5）
- [x] 8.3 收尾：根 CLAUDE.md 技术栈表已含 Elasticsearch（状态已更新为"已接入"）；`docker compose ps` 全 healthy；子模块 CLAUDE.md 已被用户移除（跳过）；**改动提交待用户确认**

## 9. 跨任务契约确认

- [x] 9.1 与 TASK-02 对齐共享契约：`es_sync_task` 表结构（biz_type/biz_id/action/sync_status/retry_count/last_error/create_time/update_time）与 `todolist/00-总览` §4.1 一致，TASK-02 只读不建（验收：两服务表结构与契约字段一一对应）