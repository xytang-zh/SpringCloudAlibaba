## 1. 后端：评论列表排序反转（最新在前）

- [x] 1.1 `CommentServiceImpl#pageByArticle`（`spring-cloud-blog/.../service/impl/CommentServiceImpl.java` L85-98）将 `orderByAsc(Comment::getCreateTime)` 改为 `orderByDesc`，同步更新方法内注释（说明"最新在前，发表后第一页即见，加载更多取更早评论"）
- [x] 1.2 编译验证：`mvn compile -pl spring-cloud-services/spring-cloud-blog -am -DskipTests` 通过（Checkstyle validate 阶段无违规）

## 2. 前端：CommentPanel 发表/回复乐观插入

- [x] 2.1 `submitComment`（`vue-web-ui/src/components/CommentPanel.vue` L109-133）：捕获 `createComment` 返回的 `CommentVO`，成功后 `unshift` 到 `comments.value` 顶部并 `total.value + 1`，移除 `await load()` 整表重置（保留清空输入/成功提示/防重复提交）
- [x] 2.2 `submitReply`（L136-166）：同理捕获 `replyComment` 返回 VO 乐观插入（二级回复经 `grouped` 自动归集到父评论回复区顶部），移除 `await load()`
- [x] 2.3 新增去重工具：`load()` 追加时按 `id` 过滤已在列表中的记录（防乐观插入与降序分页滑窗重叠导致重复）

## 3. 前端：加载更多改为分页游标

- [x] 3.1 `load()`（L93-106）改为服务端游标：新增 `nextPage` ref（重置为 1，成功后按 `data.hasNext` 记录 `data.page + 1`），`append=true` 时直接用游标请求，不再用 `Math.ceil(length / PAGE_SIZE) + 1` 推算页码
- [x] 3.2 `hasMore`（L75）判断从 `comments.length < total` 改为基于 `nextPage > 0`（乐观插入使 length/total 比较失效）；删除评论后的整表重置仍保留（调 `load()` 时清空游标）

## 4. 文档同步与验收

- [x] 4.1 更新 `vue-web-ui/packages/api/src/services/comment.ts` L12 过时注释（"仅返回已审核评论" → "仅返回对外可见评论（创建即 APPROVED）"）
- [x] 4.2 类型与规范验证：`pnpm typecheck` 通过；分支/大括号/命名符合前端 CLAUDE.md 红线
- [x] 4.3 浏览器验收（dev server 5173 + 后端服务已启动）：① 发表一级评论 → 立即出现在评论列表顶部、文章评论数 +1；② 加载若干页后对某条旧评论回复 → 回复显示在该评论回复区顶部且已加载内容不被清空；③ 连续点击"加载更多" → 评论不重复、不遗漏；④ 未登录操作仍提示跳登录页（回归）

## 5. 验收暴露的补充修复（Comment 审计字段自动填充）

> 4.3 验收时发现：创建/回复接口返回的 `CommentVO.createdAt` 为 null → 前端乐观插入渲染 `formatTime(null)` 崩溃，列表不显示新评论。根因：`Comment` 实体审计字段漏标 `@TableField(fill=...)`，`MetaObjectHandlerImpl` 的
> insert 填充只在字段标注 fill 后触发，插入后内存实体 `createTime` 未回填（DB 默认值仅补齐库内数据）；system 侧 User/Role/Menu 等实体均有标注，blog 合并时遗漏。

- [x] 5.1 `Comment` 实体补齐审计注解（`createTime`=INSERT、`updateTime`=INSERT_UPDATE、`deleted`/`version`=INSERT），对齐 system 实体先例，创建/回复响应 VO 时间字段不再为 null
- [x] 5.2 `mvn compile`（含 Checkstyle validate）通过
- [x] 5.3 blog 服务重启后，浏览器验收 ①（发表立即置顶+评论数+1）②（回复归集+已加载内容不重置）通过；另补前端 `nickname` 空渲染防御（`charAt(0)` → `nickname?.charAt(0) ?? '匿'`，CommentPanel L306/L373）
- [x] 5.4 二次验收暴露：**PG 数据源第 2 页起分页 500**（`page=2&size=10` 服务端 500，`page=1/size=20` 与空页正常）。根因：`MybatisPlusConfig` 分页插件固定 `DbType.MYSQL`，PG 侧生成 `LIMIT offset,count` 方言 SQL 语法错误；blog 为 MySQL+PG 双数据源，方言必须按连接自动识别
- [x] 5.5 `PaginationInnerInterceptor` 改为无参构造（按数据源连接元数据自动推断方言，MySQL/PG 各自正确），注释说明原因；`mvn compile` 通过
- [x] 5.6 blog 服务加载 common 修复后回归：加载更多/分页 ②③④ 验收（依赖用户 IDEA 重启 blog），page=2 返回 200、加载更多不重不漏、未登录引导登录均通过

## 6. 用户新需求：评论区层级样式 / 布局固定 / 删除语义（对齐 评论层级.md）

> 用户在本轮验收后提出：① 回复展示为引用块格式（`用户C ▶ 用户B` 平铺缩进，参考 评论层级.md）；② 根评论删除后全部回复消失、单删仅删自己；③ 评论区固定高度，仅列表区滚动（输入框固定）；④ 目录隐藏/展开时评论宽度不变。

- [x] 6.1 回复 meta 改为 `昵称 ▶ 被回复人` 格式；回复区改为 Markdown 引用块样式（3px 左边线 + border-light 中性浅底 + 圆角），所有回复平铺同一缩进层级（CommentPanel 模板 + `.comment-item__replies` 样式）
- [x] 6.2 删除语义验证：单删回复 → 根与其他回复保留；删根 → 全部回复消失（接口级联 + UI 即时刷新均通过）
- [x] 6.3 评论区固定高度：`.comment-col__inner` 改 `md:h-[calc(100vh-112px)] md:flex md:flex-col`；CommentPanel 内部 n-spin（`.comment-panel__spin` + `:deep(.n-spin-content)`）与列表区参与 flex 压缩，滚动仅发生在列表区（571/1056 实测），输入框与标题固定
- [x] 6.4 目录切换评论列宽度不变：`ArticleDetail` grid 评论列由 `1fr` 改为固定 `22rem`（收起目录用 `0fr` 列仍不影响），实测 352px 恒定
- [x] 6.5 数据链路缺陷修复：**回复的回复**（parent 指向二级评论）旧级联只删一层、前端不归集 → 后端 deleteComment 改 BFS 逐层收集全部后代（`CommentServiceImpl`），前端 `grouped` 沿 parentId 链回溯到根归集平铺；三级嵌套（A→B→C）删 A 后全部消失验证通过
- [x] 6.6 确认删除弹窗文案昵称兜底（`comment.nickname || '该用户'`，防 null 显示）；`pnpm typecheck` 与 `mvn compile` 通过；测试数据与 Redis 计数已清理（文章 1008 评论归 0）