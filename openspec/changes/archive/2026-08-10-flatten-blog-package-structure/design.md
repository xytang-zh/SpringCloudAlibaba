# Design: 拍平 spring-cloud-blog 包结构

## Context

现状 `com.xytang.blog` 下按业务子域拆包且内嵌技术分层，包路径过深（`blog.article.service.impl.ArticleServiceImpl`）；`spring-cloud-system` 服务则为纯技术分层（`blog.article.controller`）。本次将四个子域目录（`article`/`chat`/`comment`/`social`）拍平为单一技术分层，与 system 服务风格统一。动机详见 proposal.md。

约束：
- 全库对 `com.xytang.blog.{article|chat|comment|social}` 的引用集中在 blog 服务内部（91 文件 / 244 处），外部服务无引用
- `article` 与 `comment` 子包各有一个同名 `EsIndexInitializer` 与 `EsSyncTask`，平铺后必须重命名
- MyBatis XML 仅 `ArticleMapper.xml` 一个，含 namespace 与 resultType 全限定名
- 运行时行为（接口路径、双数据源、ES 索引、XXL-JOB、Dubbo 契约）不受包路径影响，本次为纯 Java 结构重构

## Goals / Non-Goals

**Goals:**
- 删除 `article`/`chat`/`comment`/`social` 四个子包目录，`com.xytang.blog` 下直接为技术分层目录
- 解决同名类冲突，保持 Spring Bean 装配与 MyBatis 映射不变
- 编译与 checkstyle 通过，运行行为零变化

**Non-Goals:**
- 不合并 `ArticleEsSyncTask`/`CommentEsSyncTask`（虽共用表 `blog_es_sync_task`，但保留两个类的重命名，不做实体归并）
- 不改变 `@DS` 数据源归属、不调整 API 路径、不触碰 system 服务

## Decisions

### D1: 目标目录结构（技术分层平铺）

```
com.xytang.blog
├── config/       SaTokenConfig / CaffeineConfig / HotWeightProperties
├── controller/   ArticleController / BrowseHistoryController / ColumnController /
│                 ChatController / CommentController / FollowController / NotificationController
├── service/      7 个接口 + impl/ 7 个实现
├── mapper/       ArticleMapper / EsSyncTaskMapper→ArticleEsSyncTaskMapper / ColumnMapper /
│                 ColumnSubscribeMapper / FavoriteMapper / LikeRecordMapper / CommentMapper /
│                 CommentLikeMapper / CommentEsSyncTaskMapper / ChatConversationMapper /
│                 ChatMessageMapper / FollowMapper / MessageMapper
├── entity/       Article / ArticleBrowseHistory / ArticleEsSyncTask / Column / ColumnSubscribe /
│                 Favorite / LikeRecord / Comment / CommentLike / CommentEsSyncTask /
│                 ChatConversation / ChatMessage / Follow / Message
├── dto/          ArticleCreateDTO / ArticlePageQuery / ColumnCreateDTO / ChatMessageSendDTO /
│                 CommentAuditDTO / CommentCreateDTO / CommentReplyDTO
├── vo/           ArticleVO / ArticleDetailVO / ArticleSearchVO / ArticleStatsVO / ColumnVO /
│                 ChatConversationVO / ChatMessageVO / CommentVO / CommentMyVO / CommentSearchVO /
│                 MessageVO / UserVO
├── es/           ArticleIndex / ArticleEsSyncService / ArticleSearchService / ArticleEsIndexInitializer /
│                 CommentIndex / CommentEsSyncService / CommentSearchService / CommentEsIndexInitializer
├── job/          ArticleEsSyncReporter / BrowseHistoryCleanJob / CommentCountFlushJob /
│                 DefaultEsSyncReporter / EsSyncCompensateJob / EsSyncReporter / ViewCountFlushJob
├── rpc/          NotificationRpcServiceImpl
├── ws/           ChatWebSocketHandler
└── exception/    EsSyncException
```

与 `spring-cloud-services/CLAUDE.md` §3 标准服务结构一致；`es`/`job`/`rpc`/`ws`/`exception` 为 blog 特有技术层，保留顶层目录。

**替代方案**：保留子域层（现状）——否决，层级深且与 system 不一致；合并为 2 个子域（article+comment、social+chat）——否决，用户选定全平铺。

### D2: 同名类重命名策略

| 原类 | 目标类 | 说明 |
|------|--------|------|
| `article/es/EsIndexInitializer` | `ArticleEsIndexInitializer` | `@Component("articleEsIndexInitializer")` Bean 名保持不变 |
| `comment/es/EsIndexInitializer` | `CommentEsIndexInitializer` | `@Component("commentEsIndexInitializer")` Bean 名保持不变 |
| `article/entity/EsSyncTask` | `ArticleEsSyncTask` | 表 `blog_es_sync_task`，`biz_type=article` |
| `comment/entity/EsSyncTask` | `CommentEsSyncTask` | 表 `blog_es_sync_task`，`biz_type=comment` |
| `article/mapper/EsSyncTaskMapper` | `ArticleEsSyncTaskMapper` | 与 `CommentEsSyncTaskMapper` 命名对称 |

**替代方案**：合并 `EsSyncTask` 为单一实体（字段一致、同表）——否决，超出纯重构范围，行为语义（biz_type 区分）需额外验证。

**决策理由**：保留两个类加业务前缀，改动面最小、语义清晰；`@Component`/`@Service`/`@Mapper` 的 Bean 名不冲突（article 侧已带前缀），无需改装配。

### D3: MongoDB 文档类归属

`article/browsehistory/ArticleBrowseHistory` 归入 `entity` 目录（blog 服务无独立 `document` 目录先例，随实体类平铺，语义由类名表达）。

### D4: 引用同步更新清单

- 全部 Java 文件 `import com.xytang.blog.{article|chat|comment|social}.*` → `import com.xytang.blog.{分层}.*`（约 244 处）
- 重命名类的 `import` 与用法（`EsIndexInitializer`→`ArticleEsIndexInitializer`/`CommentEsIndexInitializer`、`EsSyncTask`→`ArticleEsSyncTask`/`CommentEsSyncTask`、`EsSyncTaskMapper`→`ArticleEsSyncTaskMapper`）
- `resources/mapper/ArticleMapper.xml`：`namespace="com.xytang.blog.article.mapper.ArticleMapper"` → `com.xytang.blog.mapper.ArticleMapper`，`resultType` 中 `com.xytang.blog.article.vo.ArticleVO` → `com.xytang.blog.vo.ArticleVO`
- `spring-cloud-blog/CLAUDE.md` 包结构描述

## Risks / Trade-offs

- **import 遗漏导致编译失败** → 分步执行：先重命名同名类，再统一移动文件，最后全局替换 import；以 `mvn compile` 编译通过为验收兜底
- **Bean 名/`@DS` 注解随移动丢失** → 文件移动仅改 `package` 声明与类名，类内注解、字段、方法原样保留；重命名类仅改类名与 @Component 名对应关系
- **MyBatis XML 与 mapper 接口失配** → 仅 `ArticleMapper.xml` 一个文件，namespace/resultType 手工核对后以编译+启动自检兜底
- **git 历史追踪** → 目录搬移使用 `git mv` 保留 rename 检测，便于 review

## Migration Plan

1. 重命名 4 组同名类 + `EsSyncTaskMapper`→`ArticleEsSyncTaskMapper`（同步改类内引用）
2. 按 D1 目标结构移动全部 89 个文件（`git mv`），更新各文件 `package` 声明
3. 全局替换 import 与 mapper XML 全限定名
4. `mvn -pl spring-cloud-services/spring-cloud-blog -am compile` 验证编译，`mvn checkstyle:check` 验证规范
5. 更新 `spring-cloud-blog/CLAUDE.md` 与 OpenSpec 主 spec（经 `/opsx:sync`）

## Open Questions

无。`ArticleBrowseHistory` 归属、mapper 对称改名等均已在本设计内决策，不阻塞实施。