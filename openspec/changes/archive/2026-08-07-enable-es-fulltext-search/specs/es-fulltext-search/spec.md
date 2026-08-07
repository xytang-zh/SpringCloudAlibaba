## Purpose

定义 Elasticsearch 全文检索接入的行为契约：article/comment 服务维护 ik 分词的博客索引、全量与增量数据同步及 `es_sync_task` 兜底、文章与评论搜索接口的高亮返回，以及前端真实搜索页的展示与安全行为，作为 ES 从"容器就绪"到"服务可用"的验收基线。

## ADDED Requirements

### Requirement: ES 索引定义与 ik 中文分词

系统 SHALL 为博客文章与评论建立独立索引：article 服务维护文章索引、comment 服务维护评论索引，索引在服务启动时幂等创建（已存在则跳过不重建）。索引字段 SHALL 对齐文章/评论实体，其中文章标题、摘要、正文与评论内容等文本字段 SHALL 使用 ik 中文分词（ik_max_word），其余字段按类型映射（ID/计数为数值、状态为数值、时间戳为日期）。

#### Scenario: 服务启动自动创建索引

- **WHEN** article 或 comment 服务启动且 ES 可达
- **THEN** 对应索引（文章索引 / 评论索引）被创建；若索引已存在则不重复创建、不丢失已有文档

#### Scenario: 中文分词生效

- **WHEN** 对文章索引的中文文本字段执行 ik 分词分析
- **THEN** 返回中文词元（如"企业级一体化智能管理平台"被切分为有语义的中文词元），而非按字切分

### Requirement: 全量索引同步

系统 SHALL 支持将存量数据全量灌入索引：首次启动（开关开启时）或手动触发时，SHALL 从文章表拉取已发布（status=3）文章、从评论表拉取已审核（status=2）评论，分页批量写入索引。全量同步 SHALL 幂等，按业务主键覆盖写，重复执行不产生重复文档。

#### Scenario: 首次启动全量灌入

- **WHEN** 开关开启时服务首次启动
- **THEN** 已发布文章与已审核评论分批写入索引，索引文档数等于符合条件的存量数据量

#### Scenario: 手动触发全量重建

- **WHEN** 管理员调用全量同步管理端点
- **THEN** 索引按存量数据重新灌入，重复执行结果一致（按主键覆盖，无重复文档）

### Requirement: 增量双写与 es_sync_task 兜底

系统 SHALL 在文章/评论写库事务提交后同步索引：发布/审核通过的进入索引，删除、下架、驳回的从索引移除。ES 写失败时 SHALL 将该同步任务落本地消息表 `es_sync_task` 兜底（记录业务类型、业务主键、动作、失败原因与重试次数），供定时补偿任务消费。

`es_sync_task` 表 SHALL 由 article 服务在 MySQL 库、comment 服务在 PostgreSQL 库各建一张，两表结构 SHALL 与共享契约对齐（业务类型 article/comment、业务主键、动作 CREATE/UPDATE/DELETE、同步状态 0=pending/1=success/2=failed、重试次数、最近失败原因、创建/更新时间）。

#### Scenario: 发布后索引一致

- **WHEN** 一篇文章发布成功（写库事务提交）
- **THEN** 该文章文档写入索引，可被搜索

#### Scenario: ES 写失败落兜底表

- **WHEN** 文章/评论写库成功但 ES 写入失败
- **THEN** 业务数据不回滚，`es_sync_task` 出现一条 pending 记录（含业务主键与失败原因），供后续补偿任务重试

#### Scenario: 删除/下架/驳回后索引移除

- **WHEN** 文章被删除或评论被驳回、下架
- **THEN** 对应 ES 文档从索引移除，不再出现在搜索结果中

### Requirement: 文章搜索接口

系统 SHALL 提供文章搜索接口 `GET /api/article/articles/search`，入参为关键字 `keyword` 与分页参数 `page`/`size`，匿名（未登录）可访问。接口 SHALL 仅返回已发布（status=3）且已入索引的文章，结果按相关度排序，标题/摘要命中部分 SHALL 以高亮标记包裹返回，出参为文章分页结果（含 ID、标题、摘要高亮片段、作者、封面、发布时间、互动计数）。

#### Scenario: 关键词命中文章

- **WHEN** 未登录用户以关键字调用文章搜索接口
- **THEN** 返回命中文章的 `PageResult`，标题/摘要命中部分带高亮标记，不含未发布文章

#### Scenario: 无命中返回空结果

- **WHEN** 关键字在索引中无任何命中
- **THEN** 返回空的 `PageResult`（total=0，records 为空），不报错

### Requirement: 评论搜索接口

系统 SHALL 提供评论搜索接口 `GET /api/comments/search`，入参为关键字 `keyword` 与分页参数 `page`/`size`，匿名可访问。接口 SHALL 仅返回已审核（status=2）且已入索引的评论，结果含评论内容高亮片段、所属文章 ID 与标题、评论者昵称、创建时间。

#### Scenario: 关键词命中评论

- **WHEN** 用户以关键字调用评论搜索接口
- **THEN** 返回命中评论的 `PageResult`，评论内容命中部分带高亮标记，并含所属文章标题

#### Scenario: 匿名可访问

- **WHEN** 未登录用户调用评论搜索接口
- **THEN** 正常返回结果，不要求登录、不返回未审核评论

### Requirement: ES 连接配置外置

article 与 comment 服务的 ES 连接信息（地址、账号、密码）SHALL 通过 Nacos 配置注入，账号密码 SHALL 支持环境变量覆盖，禁止硬编码凭据；配置变更 SHALL 同步写入 Nacos 配置快照，保证清卷重建后配置不丢失。

#### Scenario: 配置经 Nacos 注入

- **WHEN** 检查 article/comment 服务配置
- **THEN** ES 连接包含地址、账号、密码配置项，密码默认空且由环境变量注入，仓库代码无明文凭据

#### Scenario: 清卷重建配置保留

- **WHEN** 重放 Nacos 配置快照后重新启动服务
- **THEN** ES 连接配置仍存在并生效，无需人工补录

### Requirement: 前端搜索页

前端搜索页 SHALL 从 URL 关键字参数读取关键字，监听其变化并请求文章搜索接口（仅文章搜索）。命中结果 SHALL 展示为文章列表：标题可点击跳转详情、摘要展示高亮片段；高亮片段渲染前 SHALL 先对原文做 XSS 转义，再将高亮标记替换为高亮样式，禁止直接渲染未转义的命中原文。列表 SHALL 支持分页，无结果时 SHALL 展示空态。

#### Scenario: 关键字搜索展示结果

- **WHEN** 用户访问搜索页并携带关键字 `q=博客`
- **THEN** 页面请求文章搜索接口，展示命中文章列表，标题/摘要命中词以高亮样式呈现，翻页可查看更多结果

#### Scenario: XSS 注入不被执行

- **WHEN** 关键字或命中原文包含 `<script>` 等 HTML 片段
- **THEN** 页面以纯文本/转义形式展示命中内容，脚本不执行，无 XSS 注入

#### Scenario: 无结果空态

- **WHEN** 搜索无任何命中
- **THEN** 页面展示空结果提示，不展示报错或空白

#### Scenario: 关键字变化自动刷新

- **WHEN** 用户在同一搜索页修改并提交新的关键字
- **THEN** 页面自动以新关键字重新请求并刷新结果列表