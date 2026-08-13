## Why

文章详情页当前整页随内容长度滚动，底部残留页脚文案与"返回列表"按钮，用户体验与主流博客详情页（固定视口、内容区/评论区各自独立滚动）不一致；同时评论区再次出现"不显示评论"：经排查 PG `blog_comment` 表 33 条评论全部 `deleted=1`（被逻辑删除），列表查询被 `@TableLogic` 过滤后返回空，且删除操作无任何审计记录，无法追溯与二次排查。

## What Changes

- **详情页固定视口布局**：页面整体禁止滚动（`h-screen + overflow-hidden`），仅正文内容区（含大纲/目录）与评论区各自独立滚动；评论区顶部的评论输入框与发表按钮区域固定不滚动
- **移除"返回列表"按钮**：文章内容区顶部的"← 返回列表"入口删除（详情页不再提供该返回路径）
- **移除页脚**：详情页底部不再显示公共布局的页脚（"Sca 博客 · 企业级一体化智能管理平台示例"）——采用公共布局按详情页路由隐藏页脚，其他公开页（Home/Search 等）页脚保留
- **修复评论不显示**：
  - 一次性数据恢复：PG `blog_comment` 全部（或指定文章）`deleted=1 → deleted=0` 复位，恢复对外可见
  - 评论计数校准：恢复后重置 Redis 评论数计数（`spring-cloud:blog:comment:count:*`）与 MySQL 基线值，消除 "Redis=4 / PG 实际 0" 的不一致
  - 删除审计加固：`CommentServiceImpl.deleteComment` 级联删除时输出结构化审计日志（操作人/目标评论/级联数量/文章 ID），并同步写 MongoDB 操作日志集合，使误删可追溯
- **非目标（Non-Goals）**：
  - 不改动其他公开页（Home/Search/Login 等）的布局与页脚
  - 不引入"回收站/软删恢复"能力，不做权限模型变更
  - 不改动文章详情接口契约与评论接口契约（路径/入参/出参）

## Capabilities

### New Capabilities

- 无

### Modified Capabilities

- `blog-detail-page`: 详情页布局需求从"整页滚动三栏"变更为"固定视口多栏、内容区与评论区独立滚动、无返回列表按钮、无页脚"
- `comment-postgres`: 新增删除审计要求（删除操作可追溯：操作人/级联范围/时间），保障对外可见评论的可得性基线

## Impact

- **前端**：
  - `vue-web-ui/src/views/ArticleDetail.vue` — 固定视口布局改造（容器禁滚、内容列/TOC/评论列内部滚动、删除返回按钮）
  - `vue-web-ui/src/layouts/PublicLayout.vue` — 详情页路由下隐藏页脚
  - `vue-web-ui/src/components/CommentPanel.vue` — 输入区固定、列表区滚动（已具备 flex 压缩骨架，核对滚动边界）
  - `vue-web-ui/uno.config.ts` / `packages/uno-preset/src/index.ts` — 如需新增布局语义 token
- **后端**：
  - `spring-cloud-blog` 的 `CommentServiceImpl.java` — 删除评论审计日志 + 计数校准辅助方法
  - MongoDB 操作日志集合（`common_operation_log`，blog 服务侧写入）— 删除审计落库
- **数据（一次性运维）**：PG `script/sql/postgres/01-spring-cloud-blog.sql` 对应库表数据复位（`UPDATE blog_comment SET deleted=0 WHERE deleted=1`）；Redis 计数 Key 重置
- **文档**：`openspec/specs/blog-detail-page`、`openspec/specs/comment-postgres` 主 spec 同步（sync-specs 或随本变更归档时更新）