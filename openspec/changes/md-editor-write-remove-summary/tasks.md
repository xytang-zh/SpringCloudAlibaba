## 1. 前端：md-editor-v3 集成

- [x] 1.1 在 `vue-web-ui/package.json` 新增 `md-editor-v3` 依赖（pnpm 安装，v6.5.6），按版本引入样式（`md-editor-v3/lib/style.css`）
- [x] 1.2 新增 `packages/api/src/services/file.ts`：`uploadImage(file)` 封装 FormData POST `/api/system/files/upload`，返回图片 URL
- [x] 1.3 重写 `views/article/Write.vue`：`<MdEditor v-model="form.contentMd" :on-upload-img="handleUploadImg" preview-theme="github">`，内置目录大纲（catalog 按钮）、分屏预览；移除 summary 输入框；`handleUploadImg` 逐个上传后 `callback([{url,alt,title}])`，失败提示不中断

## 2. 后端：移除 summary + 生成 excerpt

- [x] 2.1 新增 `MarkdownTextUtil`（blog 服务 util 包）：正则去 Markdown 语法得纯文本，折叠空白取前 100 字（`EXCERPT_LEN=100`）
- [x] 2.2 `Article` 实体、`ArticleCreateDTO` 移除 `summary`；`ArticleVO` 移除 `summary` 并新增 `excerpt`（不入库）
- [x] 2.3 `ArticleServiceImpl` 的 `toVO` 用 `MarkdownTextUtil` 从 `contentMd` 生成 `excerpt`
- [x] 2.4 `ArticleDetailVO` 移除 `summary`；`BrowseHistoryVO` 移除 `summary` 并新增 `excerpt`
- [x] 2.5 `BrowseHistoryServiceImpl.toVOList` 用 `MarkdownTextUtil` 生成 `excerpt`
- [x] 2.6 编译验证：`mvn compile -pl spring-cloud-services/spring-cloud-blog -am`（checkstyle 通过）

## 3. 后端：ES 搜索正文片段高亮

- [x] 3.1 `ArticleIndex` 移除 `summary` 字段（保留 `content`）
- [x] 3.2 `ArticleSearchService`：multiMatch 字段改 `["title","content"]`、高亮字段改 `["title","content"]`；`ArticleSearchVO.summary` 改为 `contentSnippet`（content 高亮片段，无高亮回退截断 content 前 ~150 字）
- [x] 3.3 `ArticleEsSyncService`、`ArticleEsIndexInitializer` 移除 `summary` 相关处理（SyncService 改用 `MarkdownTextUtil.plainText` 索引纯文本）
- [x] 3.4 编译验证：`mvn compile -pl spring-cloud-services/spring-cloud-blog -am`

## 4. 数据库表结构

- [x] 4.1 `script/sql/mysql/05-sca-blog-tables.sql` 的 `CREATE TABLE blog_article` 移除 `summary VARCHAR(512)` 列
- [x] 4.2 `script/sql/mysql/07-sca-seed.sql` 的 `INSERT INTO blog_article` 移除 summary 列与对应值（12 篇）
- [x] 4.3 记录已有库迁移步骤：`ALTER TABLE blog_article DROP COLUMN summary;`（手工执行）；ES 移除 `blog_article` 索引重建 + 全量同步

## 5. 前端：类型与组件同步

- [x] 5.1 `packages/types/src/blog.ts`：`ArticleVO.summary`→`excerpt`；`ArticleDetailVO`/`ArticleCreateDTO` 移除 `summary`；`ArticleSearchHit.summary`→`contentSnippet`；`social.ts` 的 `BrowseHistoryVO.summary`→`excerpt`
- [x] 5.2 `components/ArticleCard.vue`：`article.summary`→`article.excerpt`（空则不渲染预览行）
- [x] 5.3 `views/Search.vue`：搜索结果内容摘要改用片段字段高亮渲染
- [x] 5.4 `views/home/History.vue`：`toArticle` 映射 `summary`→`excerpt`

## 6. 验证

- [x] 6.1 `pnpm typecheck` 通过
- [x] 6.2 `pnpm build` 通过
- [ ] 6.3 浏览器走查：撰写页分屏预览/目录大纲/图片上传；首页/收藏/点赞/历史/我的文章/草稿卡片展示自动摘要；搜索展示正文片段高亮；后端接口不再返回 summary
  - [x] 6.3a 前端走查通过：撰写页 md-editor-v3 渲染（分屏预览 h1 渲染、目录面板显示标题、图片上传接口返回 MinIO URL）；摘要输入框已移除
  - [ ] 6.3b 后端运行验证：重启 blog 服务后验证文章列表返回 `excerpt`、浏览历史返回 `excerpt`、搜索返回 `contentSnippet`、接口不再返回 `summary`