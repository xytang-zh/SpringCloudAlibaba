## Purpose

定义 MongoDB 中操作日志、行为埋点、文章草稿箱、文章浏览历史四个集合的结构与初始化契约，按「日志/埋点就近写入跨服务共享、博客内容归 blog」拆分为 spring-cloud-common 与 spring-cloud-blog 两库。

## Requirements

### Requirement: 集合自动初始化

MongoDB 容器首次启动 SHALL 自动初始化两个库的四个集合：`spring-cloud-common` 库下 `common_operation_log`（操作日志）、`common_behavior_trace`（行为埋点）；`spring-cloud-blog` 库下 `blog_article_draft`（文章草稿箱）、`blog_article_browse_history`（文章浏览历史）。初始化脚本 SHALL 以 JS 脚本形式挂载到 MongoDB 容器的初始化目录，容器重建卷后 SHALL 可重复初始化。

#### Scenario: 四集合按库就位

- **WHEN** MongoDB 容器首次启动（或清卷后重建）
- **THEN** `spring-cloud-common` 库存在 `common_operation_log`、`common_behavior_trace`，`spring-cloud-blog` 库存在 `blog_article_draft`、`blog_article_browse_history`，且旧库 `sca_log` 与旧集合名不存在

#### Scenario: 初始化脚本挂载于 MongoDB 容器

- **WHEN** 检查 compose 中 MongoDB 服务的 `volumes`
- **THEN** 存在指向 `script/sql/mongodb/` 初始化目录的挂载

### Requirement: 操作日志集合结构

`common_operation_log` 集合中的文档 SHALL 记录：`traceId`（链路追踪）、`userId`/`username`（操作人）、`module`（模块）、`action`（动作）、`requestMethod`/`requestUri`（请求）、`params`（参数摘要，含敏感字段脱敏）、`resultMsg`（结果）、`costMs`（耗时）、`ip`（来源 IP）、`createTime`；`createTime` SHALL 建立索引以支持按时间检索。

#### Scenario: 操作日志文档结构

- **WHEN** 向 `common_operation_log` 写入一条操作记录
- **THEN** 文档包含操作人、模块/动作、请求与参数摘要、结果、耗时、IP、时间戳字段，且敏感参数不以明文存储

### Requirement: 行为埋点集合结构

`common_behavior_trace` 集合中的文档 SHALL 记录：`userId`（用户）、`eventType`（事件类型，如 page_view/click/search）、`pageUrl`/`resourceId`（页面或资源）、`ext`（扩展属性，JSON）、`ip`、`createTime`；`eventType` 与 `createTime` SHALL 建立复合索引以支持行为分析。

#### Scenario: 行为埋点文档结构

- **WHEN** 写入一条用户行为埋点
- **THEN** 文档包含用户、事件类型、页面/资源、扩展属性与时间戳字段，可按事件类型与时间检索

### Requirement: 文章草稿箱集合结构

`blog_article_draft` 集合中的文档 SHALL 记录：`authorId`/`authorName`（作者）、`title`（标题）、`contentMd`（Markdown 原文）、`categorySlug`/`tagSlugs`（分类与标签）、`autoSaveTime`（自动保存时间）、`createTime`/`updateTime`；`authorId` 与 `updateTime` SHALL 建立复合索引以支撑"我的草稿"列表。

#### Scenario: 草稿文档结构

- **WHEN** 写入一篇文章草稿
- **THEN** 文档包含作者、标题、Markdown 原文、分类/标签、保存时间与时间戳字段，可按作者与更新时间查询且仅作者可见

### Requirement: 文章浏览历史集合结构

`blog_article_browse_history` 集合中的文档 SHALL 记录：`userId`（浏览者）、`articleId`（文章）、`browseDate`（浏览日期，YYYY-MM-DD）、`browseTime`（最近浏览时间）；(userId, articleId, browseDate) SHALL 建立唯一索引实现同日去重，`userId` 与 `browseTime` SHALL 建立倒序索引支撑"我的浏览历史"列表。

#### Scenario: 同日去重

- **WHEN** 同一天重复浏览同一篇文章
- **THEN** 命中唯一索引更新 `browseTime`，不新增重复文档；跨天浏览生成新文档