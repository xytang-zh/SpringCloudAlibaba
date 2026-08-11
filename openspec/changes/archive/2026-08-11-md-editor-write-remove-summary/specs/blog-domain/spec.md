## ADDED Requirements

### Requirement: 文章内容预览

系统 SHALL 为已发布与草稿文章生成内容预览（`excerpt`），由文章 Markdown 正文去除 Markdown 语法后取前约 100 字生成，供列表页（首页/收藏/点赞/历史/我的文章/草稿/搜索）以卡片形式展示；`excerpt` 不入库持久化，SHALL 随正文实时生成。

#### Scenario: 列表展示内容预览

- **WHEN** 前端请求文章列表接口（首页/收藏/点赞/我的文章/草稿等）
- **THEN** 每条文章返回自动生成的内容预览 `excerpt`，列表卡片展示该预览

#### Scenario: 无正文时预览为空

- **WHEN** 文章正文为空或仅含空白
- **THEN** 返回的 `excerpt` 为空串，列表卡片不展示预览行

## MODIFIED Requirements

### Requirement: 全文搜索

系统 SHALL 提供基于 Elasticsearch 的文章全文检索，支持中文分词、搜索建议（前缀自动补全）、结果高亮与分页，且 SHALL 在文章发布/更新/删除后保持索引一致（增量同步 + 定时全量重建兜底）。

#### Scenario: 关键词搜索

- **WHEN** 用户提交关键词与分页参数搜索文章
- **THEN** 返回匹配文章分页结果，标题与正文命中片段带高亮标记

#### Scenario: 搜索建议

- **WHEN** 用户输入前缀 `Spr`
- **THEN** 返回以 `Spr` 开头或相关的建议词列表（如 Spring）

#### Scenario: 索引一致性兜底

- **WHEN** 增量同步失败且定时补偿任务执行
- **THEN** 系统重试同步或全量重建索引，已发布文章可被搜索

### Requirement: 草稿状态查询

系统 SHALL 支持按当前用户查询 DRAFT 状态文章列表，草稿 SHALL 仅作者可见，不进入公开列表与搜索结果。

#### Scenario: 查询我的草稿

- **WHEN** 登录用户查询自己的草稿列表
- **THEN** 返回该用户全部 DRAFT 状态文章，含标题、内容预览、修改时间

#### Scenario: 草稿不公开

- **WHEN** 未登录用户请求公开文章列表
- **THEN** 结果中不包含任何 DRAFT 状态文章