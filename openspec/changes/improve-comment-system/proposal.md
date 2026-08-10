# Proposal: 完善博客评论功能(知乎风格评论区 + 点赞/收藏图标 + 移除审核)

## Why

博客详情页已有评论区骨架(`CommentPanel.vue` + blog 服务评论模块),但存在明显短板:评论区交互与知乎差距大(无删除入口、点赞/回复无图标)、文章点赞/收藏按钮纯文本无图标、后端评论内容未做 XSS/敏感词过滤(违反安全红线)、评论数与文章数据不一致。

**范围决策(与会者拍板)**:本变更同时移除评论与文章的**审核能力**——评论/文章创建即对外可见,不再走 PENDING→APPROVED/REJECTED 状态机;后台保留"评论管理"页,管理员可直接删除不当评论(替代审核处置)。理由:个人博客场景审核链路价值低,移除后交互更直接、代码更简。

## What Changes

**后端(spring-cloud-blog)**
- 移除评论审核:删除 `pending`/`audit` 接口与 `CommentAuditDTO`,评论 `create`/`reply` 创建即 APPROVED 对外可见
- 移除文章审核:删除文章 `pending`/`audit` 接口与 `ArticleStatsVO.pendingArticles`(文章本就直接发布,审核为空壳)
- 新增 `DELETE /api/comments/{id}` 删除评论(本人或管理员,`@TableLogic` 软删并级联其二级回复,同步评论数 DECR 与 ES 移除)
- 新增 `GET /api/comments/manage` 管理员全量评论列表(运营处置)
- 评论内容 XSS 过滤(Jsoup 清洗纯文本)+ 敏感词过滤(sensitive-word 命中替换 `*`)后存纯文本
- 评论数一致性:评论创建即 INCR Redis,删除时 DECR;`CommentCountFlushJob` 定时回写 MySQL
- 文章详情 `ArticleDetailVO` 增加 `liked`/`favorited`(登录标注),评论区 `CommentVO` 增加 `mine`(是否本人)

**前端(vue-web-ui)**
- `CommentPanel` 重构为知乎风格评论区:顶部写评论、下方列表(头像/昵称/时间/内容/操作栏)、二级回复缩进与 @ 人名、点赞/回复/删除图标、发表后立即展示、删除自己评论入口(本人或管理员)
- 文章详情页点赞/收藏按钮加图标(ThumbsUp/Star),未点击灰色、已点击黄色
- `CommentAudit.vue` 改造为 `CommentManage.vue`(全量评论列表 + 删除),`ArticleAudit.vue` 移除
- `MyComments.vue` 移除审核状态标签,`Stats.vue` 移除待审核统计

**数据库**
- `sys_menu`:删除文章管理菜单(2114)与审核按钮权限(3006/3007),评论管理菜单(2115)component 改为 `dashboard/CommentManage`

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `blog-domain`:评论需求由"审核状态机"改为"创建即生效 + 删除(本人/管理员)+ 敏感词/XSS 过滤 + 评论数一致性";文章需求移除审核
- `blog-detail-page`:增强"评论区交互"(知乎风格 UI、图标、删除入口、直发可见)+ 文章点赞/收藏按钮图标与状态色
- `dashboard`:评论管理页由"审核"改为"处置"(全量列表 + 删除),文章审核页移除
- `blog-service-consolidation`:评论数一致性由"审核通过 INCR"改为"创建 INCR、删除 DECR"
- `stp-permission`:移除评论审核端点权限描述(端点已删)

## Impact

- 后端:`spring-cloud-blog`(CommentController/Service/Impl、ArticleController/Service/Impl、CommentAuditDTO 删除、CommentContentFilter 新增、ArticleDetailVO/CommentVO/ArticleStatsVO)、`spring-cloud-alibaba/pom.xml`(新增 sensitive-word 版本)
- 前端:`CommentPanel.vue`、`ArticleDetail.vue`、`CommentAudit.vue→CommentManage.vue`、`ArticleAudit.vue`(删除)、`MyComments.vue`、`Stats.vue`、`icon-map.ts`、`packages/api/src/services/{comment,article}.ts`、`packages/types/src/blog.ts`
- 数据库:`script/sql/mysql/04-sca-system-tables.sql`(菜单/按钮/role_menu 清理)
- 服务已合并:原 Proposal 写 `spring-cloud-comment`,现评论/文章同属 `spring-cloud-blog`(双数据源 master=MySQL + comment=PG)

## Non-goals

- 不做评论热评/推荐排序(保持时间序)
- 不做评论富文本(图片/表情),保持纯文本
- 不做 @ 通知站内信(MQ 事件,留待后续变更)
- 不引入三级以上无限嵌套(保持一/二级展开)
- 不调整文章列表页评论数来源(列表页仍读 `t_article.comments`)
- 不做评论按文章/KW 的运营筛选(仅全量分页 + 删除)