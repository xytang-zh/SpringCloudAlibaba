# 撰写文章引入 md-editor-v3 并移除摘要字段

## Why

撰写文章页当前为简单 `textarea`（`Write.vue`），写作时无实时预览、无目录/大纲导航、无法直接插入图片，体验差。文章 `summary` 摘要字段为冗余的手工输入，列表页内容预览依赖它，但作者常跳过或维护不一致；应移除该字段，改为由后端从正文自动生成内容预览，并同步移除数据库列、ES 索引字段与搜索摘要展示。

## What Changes

- **撰写页引入 md-editor-v3**：`Write.vue` 以 `md-editor-v3` 替换 textarea，支持分屏预览（编辑+预览同屏）、内置目录/大纲（toolbar catalog 按钮侧边展示）、图片上传（复用 `POST /api/system/files/upload` MinIO 接口，`onUploadImg` 回调插入 Markdown）。
- **移除文章摘要字段（BREAKING）**：`blog_article` 表删除 `summary` 列；后端 `Article` 实体、`ArticleCreateDTO`、`ArticleVO`、`ArticleDetailVO`、`ArticleSearchVO`、`BrowseHistoryVO`、ES `ArticleIndex` 全部移除 `summary`；前端 `ArticleVO`/`ArticleDetailVO`/`ArticleCreateDTO`/`ArticleSearchHit` 类型同步移除；撰写页摘要输入框删除。
- **自动生成内容预览**：后端在列表 VO 上新增不入库的 `excerpt` 字段，由 `contentMd` 去 Markdown 标记后取前 ~100 字生成；首页/收藏/点赞/历史/我的文章/草稿/搜索等列表卡片统一以 `excerpt` 展示。
- **ES 搜索改为正文片段高亮**：移除 `ArticleIndex.summary`，保留正文纯文本索引；搜索结果以正文命中片段高亮替代摘要高亮，`ArticleSearchVO` 由 `summary` 改为片段字段。
- **浏览历史数据同步**：`BrowseHistoryVO` 由 `summary` 改为 `excerpt`（从文章实时生成）。

## Capabilities

### New Capabilities

- `md-editor-write`: 撰写文章页集成 md-editor-v3 Markdown 编辑器——分屏预览、内置目录/大纲、图片上传，替换原 textarea 编辑体验。

### Modified Capabilities

- `blog-domain`: 文章列表内容预览由手工 `summary` 改为自动生成 `excerpt`；全文搜索由「标题/摘要高亮」改为「标题 + 正文片段高亮」；草稿列表返回内容预览替代摘要。
- `browse-history`: 浏览历史记录返回的文章数据由 `summary` 改为自动生成的 `excerpt`。

## Impact

- 前端 `vue-web-ui/`：`package.json`（新增 `md-editor-v3` 依赖）、`views/article/Write.vue`（编辑器重写）、`components/ArticleCard.vue`（`summary`→`excerpt`）、`views/Search.vue`（片段高亮）、`views/home/History.vue`（映射 `excerpt`）、`packages/types/src/blog.ts`（类型移除/新增）、`packages/api/src/services/`（新增 file 上传封装）。
- 后端 `spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/`：`entity/Article`、`dto/ArticleCreateDTO`、`vo/{ArticleVO,ArticleDetailVO,ArticleSearchVO,BrowseHistoryVO}`、`es/ArticleIndex`、`es/ArticleSearchService`、`es/ArticleEsIndexInitializer`、`es/ArticleEsSyncService`（移除 summary、生成 excerpt、ES 片段高亮）。
- 数据库：`script/sql/mysql/05-sca-blog-tables.sql`（CREATE TABLE 移除 `summary` 列）、`07-sca-seed.sql`（INSERT 移除 `summary`）；已有库提供 `ALTER TABLE blog_article DROP COLUMN summary` 手工执行。
- 规格：`openspec/specs/blog-domain`、`openspec/specs/browse-history`。

## Non-goals

- 不改文章详情页渲染（仍用 `ArticleMarkdown` + `TocNav`，本次仅改撰写页）。
- 不改文件上传后端（复用现有 system 服务 MinIO 上传接口）。
- 不新增其他编辑器/组件库，不涉及设计 token 体系（`frontend-ui-redesign` 范围）。
- `coverImage` 封面图字段保留，不在本次移除范围。