## Context

见 proposal.md — Why。现状关键点：

- 撰写页 `Write.vue` 用 `textarea` 编辑 Markdown，无预览/目录/图片上传；文章详情页已用 `ArticleMarkdown.vue` 前端渲染（后端不渲染 Markdown，存 `contentMd` 原文）。
- 后端 `summary` 字段贯穿：`Article` 实体、`ArticleCreateDTO`、`ArticleVO`/`ArticleDetailVO`/`ArticleSearchVO`/`BrowseHistoryVO`、ES `ArticleIndex` + `ArticleSearchService`（multiMatch 查 title/summary/content，highlight title/summary）。
- 数据库 `blog_article` 表含 `summary VARCHAR(512)` 列（`script/sql/mysql/05-sca-blog-tables.sql`），种子数据 `07-sca-seed.sql` 的 8 篇文章携带 summary。
- 前端 `ArticleCard`/`Search.vue`/`History.vue`/`Write.vue` 与 `packages/types/src/blog.ts` 均引用 summary。
- 文件上传已存在：`spring-cloud-system` 的 `POST /api/system/files/upload`（MinIO，需登录），前端暂无封装。
- blog 服务无 Markdown 渲染依赖（前后端分离，前端渲染）。

## Goals / Non-Goals

**Goals:**
- `Write.vue` 以 md-editor-v3 提供分屏预览 + 内置大纲 + 图片上传
- 全链路移除文章 `summary` 字段（实体/DTO/VO/ES/DB/前端类型/规格）
- 列表内容预览改为后端自动生成的 `excerpt`（不入库）
- ES 搜索改为正文片段高亮

**Non-Goals:**
- 不改文章详情页渲染（`ArticleMarkdown` + `TocNav` 保持）
- 不改文件上传后端实现（复用现有 MinIO 接口）
- 不引入后端 Markdown 渲染器（excerpt 用轻量正则工具，不加重型依赖）
- 不动 `coverImage` 封面图字段

## Decisions

### 1. md-editor-v3 集成

- **方案**：`vue-web-ui/package.json` 新增 `md-editor-v3`（最新 v4.x，pnpm 安装）。`Write.vue` 用 `<MdEditor v-model="form.contentMd" preview-theme="github" :on-upload-img="handleUploadImg" />`；内置 catalog 按钮（默认 toolbars 含目录）满足「可查看大纲」，编辑/预览结构由组件内置分屏（`preview` 工具栏切换）。按版本引入样式 `import 'md-editor-v3/lib/style.css'`（v4 路径，实施时以实际版本为准）。撰写页 `meta.noCard` 保持，标题 + 编辑器的宽幅布局，编辑器高度约 `calc(100vh - 220px)`。
- **图片上传**：新增 `packages/api/src/services/file.ts` 封装 `uploadImage(file)`（FormData POST `/api/system/files/upload`，返回 URL）。`handleUploadImg(files, callback)` 将每个文件上传后 `callback(urls.map(u => ({ url, alt, title })))`；失败 `message.error` 提示但不中断。
- **理由**：md-editor-v3 是 Vue 3 生态主流 Markdown 编辑器，内置预览/目录/上传回调，避免自研编辑器；复用现有上传接口避免重复建设。
- **替代**：自研 textarea+预览双栏 — 重复造轮子且无目录/上传，否决。

### 2. 移除 summary + 自动生成 excerpt

- **方案**：后端删 `summary`；新增 `MarkdownTextUtil`（blog 服务 `util` 包）以正则去 Markdown 语法（代码块/标题/强调/链接/图片/引用/列表标记）得纯文本，折叠空白后取前 `EXCERPT_LEN = 100` 字。`ArticleServiceImpl` 的 `toVO` 与 `BrowseHistoryServiceImpl.toVOList` 生成 `excerpt` 字段（不入库）。`ArticleVO`/`BrowseHistoryVO` 新增 `excerpt`；`ArticleDetailVO`/`ArticleCreateDTO` 移除 `summary`。
- **理由**：后端统一生成保证所有消费端（前端各页/API）一致；不入库避免数据冗余与维护成本；正则工具不引入 commonmark-java 等新依赖。
- **替代**：commonmark-java 解析后取文本 — 更健壮但引入新依赖，且正文本身需要前端渲染，后端仅需粗粒度摘要，正则足够；否决。
- **前端**：`types/blog.ts` `ArticleVO.summary`→`excerpt`；`ArticleCard` 展示 `article.excerpt`（空则不渲染）；`History.vue` 映射 `excerpt`；`Write.vue` 删摘要输入框。

### 3. ES 搜索正文片段高亮

- **方案**：`ArticleIndex` 删 `summary`（保留 `content` 纯文本）；`ArticleSearchService` multiMatch 字段改为 `["title", "content"]`，highlight 字段 `["title", "content"]`；`ArticleSearchVO.summary` 改为 `contentSnippet`，取 content 高亮片段（无高亮回退截断 content 前 ~150 字）。`ArticleEsSyncService` 与 `ArticleEsIndexInitializer` 相应移除 summary。
- **理由**：正文 `content` 已在索引中（ik 分词），高亮 content 天然产出命中片段，满足「索引正文+片段高亮」。
- **风险**：content 为长文本，高亮片段可能过长 → 前端 `line-clamp-2` 截断展示。

### 4. 数据库与迁移

- **方案**：`05-sca-blog-tables.sql` 的 `CREATE TABLE blog_article` 移除 `summary` 列；`07-sca-seed.sql` 的 INSERT 移除 summary 列与对应值。已初始化环境提供手工语句：`ALTER TABLE blog_article DROP COLUMN summary;`（对齐「SQL 需手工重放」惯例）。
- **ES 迁移**：已建 `blog_article` 索引需删索引重建（`DELETE /blog_article` + 重启触发 `ArticleEsIndexInitializer` 重建）并全量同步一次，否则旧索引残留 summary 映射。

## Risks / Trade-offs

- [正则去 Markdown 对复杂语法（表格/嵌套列表）不完美] → excerpt 仅作列表预览，取纯文本近似即可；空/异常正文兜底为空串，卡片不渲染预览行。
- [ES 已建索引残留 summary 映射] → 提供删索引重建 + 全量同步步骤（任务中明确），避免高亮字段失效。
- [md-editor-v3 版本样式路径差异] → 实施时按实际安装版本核对 CSS 导入路径与 `sanitize` 默认行为（XSS：默认开启，保持开启）。
- [excerpt 与搜索片段双字段语义] → excerpt 用于列表卡片（短文），contentSnippet 用于搜索结果（高亮片段），职责分离不混淆。

## Open Questions

- 无。三点关键歧义（摘要策略、目录呈现、ES 片段高亮）已与用户确认。