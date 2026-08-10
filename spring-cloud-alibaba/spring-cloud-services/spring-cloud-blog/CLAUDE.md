# CLAUDE.md — spring-cloud-blog 博客业务域服务

> 本文档面向 AI 编码助手，用于在 `spring-cloud-blog/` 目录下工作时提供模块约束、数据源归属与开发规范。
> 工作前**必须**先读取父目录 [`spring-cloud-services/CLAUDE.md`](../CLAUDE.md)、后端聚合 [`spring-cloud-alibaba/CLAUDE.md`](../../CLAUDE.md) 与仓库根 [`sca-fullstack-lab/CLAUDE.md`](../../../CLAUDE.md) 了解全局规范。

---

## 1. 模块定位

博客业务域服务，由原 `spring-cloud-article`（文章域）+ `spring-cloud-comment`（评论域）合并，并迁入 system 的私信模块。承载博客内容与社区互动全链路。

| 维度 | 值 |
|------|-----|
| 父 POM | `com.xytang:spring-cloud-services:1.0-SNAPSHOT` |
| 顶级包 | `com.xytang.blog` |
| 端口 | HTTP 8093 / Dubbo 20893 / XXL-JOB 10011 / WebSocket `/ws/chat` |
| 启动类 | `com.xytang.blog.SpringCloudBlogApplication` |

## 2. 双数据源（dynamic-datasource）

合并后一个服务连接两个库，**评论 Mapper 必须标 `@DS("comment")`，文章/私信 Mapper 不标（默认 master）**：

| 数据源名 | 数据库 | 承载 |
|---------|--------|------|
| `master`（primary） | MySQL `spring-cloud-blog` | 文章/专栏/互动/社交（关注/消息）/私信（blog_* 表） |
| `comment` | PostgreSQL `spring-cloud-blog`（各引擎内与 MySQL 同名） | 评论/回复/评论点赞/评论 ES 兜底表（blog_comment*） |

- 建表由 docker-initdb 统一管理（`script/sql/{mysql,postgres}/`），本服务不含 db/migration 目录、不使用 Flyway（`BlogFlywayConfig` 已移除）
- 社交模块（关注/站内消息）随建表结构重构由 system 迁入本服务，用户信息经 `SocialRpcService`（Dubbo）从 system 读取
- 文章草稿/浏览历史存 MongoDB `spring-cloud-blog` 库（blog_article_draft / blog_article_browse_history）
- **禁止跨库使用 `@Transactional`**：评论数（PG 评论 ↔ MySQL 文章）跨库，走 Redis 计数 + 定时回写（`CommentCountFlushJob`）

## 3. 包结构（技术分层平铺）

代码统一按技术分层平铺于 `com.xytang.blog` 顶级包下（原 article/chat/comment/social 子包已于结构调整时拍平），与 `spring-cloud-system` 服务风格一致：

```
com.xytang.blog
├── config/       Sa-Token 拦截 / Caffeine 本地缓存 / 热度权重配置
├── controller/   文章/分类/评论/私信/社交 RESTful API
├── service/      业务接口 + impl/ 实现
├── mapper/       MyBatis Mapper（评论相关标 @DS("comment")，其余默认 master）
├── entity/       数据库实体（文章/评论/私信/社交 + ES 同步任务）
├── dto/          入参 DTO + 分页 Query
├── vo/           出参 VO
├── es/           ES 索引与全文检索（blog_article + blog_comment 双索引）
├── job/          XXL-JOB 定时任务（ES 同步/阅读量回写/评论数回写/浏览历史清理）
├── rpc/          Dubbo Provider（NotificationRpcServiceImpl）
├── ws/           私信 WebSocket 处理器
└── exception/    业务异常
```

## 4. 服务间通信（Dubbo consumer）

- `NotificationRpcService`（system）：评论/点赞/收藏/订阅/关注站内通知
- `UserRpcService`（system）：用户角色码/权限点
- `SocialRpcService`（system）：私信关注校验 `isFollowing` + 用户简要信息 `getBriefByIds`

> 原 article↔comment 双向 RPC（`ArticleRpcService`/`CommentRpcService`）已删除，评论数改 Redis 计数。

## 5. 关键实现约定

1. **评论数一致性**：审核通过（PENDING→APPROVED）时 `CommentServiceImpl` 提交后 INCR Redis（Key `spring-cloud:blog:comment:count:{articleId}`）；文章详情读 Redis（miss 回填 MySQL）；`CommentCountFlushJob`（XXL-JOB `commentCountFlushHandler`）定时回写覆盖 MySQL `t_article.comments`
2. **路径冲突规避**：评论分页用 `GET /articles/{articleId}/comments`（避免与文章详情 `GET /articles/{id}` 冲突）
3. **Sa-Token 统一拦截**：`com.xytang.blog.config.SaTokenConfig` 合并原 article/comment 两份规则，游客放行 GET `/articles/**`、`/columns/**`、`/search`
4. **ES 双索引**：`ArticleEsIndexInitializer`/`CommentEsIndexInitializer` 两个 Bean（`articleEsIndexInitializer`/`commentEsIndexInitializer`）分别建 `blog_article`/`blog_comment`
5. **Mapper Bean 名**：ES 兜底表双 Mapper 命名 `ArticleEsSyncTaskMapper`/`CommentEsSyncTaskMapper`（避免平铺后同名冲突）

## 6. 红线（违反即拒绝）

1. ❌ 子服务 POM 覆盖父 POM 依赖版本
2. ❌ `@Autowired` 字段注入（必须 `@RequiredArgsConstructor`/Dubbo 字段注入）
3. ❌ 跨库用 `@Transactional`（必须 Redis 计数 + 回写）
4. ❌ 评论 Mapper 漏标 `@DS("comment")`
5. ❌ 评论内容未经敏感词/XSS 过滤直接存储
6. ❌ 用 `number` 类型接收/返回雪花 ID
7. ❌ 接口未加 `@SaCheckLogin`/`@SaCheckRole`
8. ❌ 业务配置硬编码（必须放 Nacos `spring-cloud-blog.yaml`）