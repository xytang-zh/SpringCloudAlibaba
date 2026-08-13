## 1. 前端：详情页固定视口布局

- [x] 1.1 `vue-web-ui/src/views/ArticleDetail.vue`：根容器 `detail-page` 改为 fixed 视口层（`left-2.5 right-2.5 top-[66px] bottom-2.5 overflow-hidden`，注释说明 66px=PublicLayout padding 10px + NavBar 56px），并补偿卡片观感（`bg-card rounded-lg border` 对齐塌缩的 n-card 背景）
- [x] 1.2 `ArticleDetail.vue`：删除内容区顶部"← 返回列表"按钮整段模板（约 232-234 行 n-button），同时移除 `navigateBack` 导入与 `useRouter` 中不再使用的引用（若已无其他使用点）
- [x] 1.3 `ArticleDetail.vue`：内容列（`content-col` / grid 中列）加 `min-h-0 overflow-y-auto`，与已有 toc 抽屉滚动形成"**内容区含大纲各自独立滚动**"；校验 lg 下 toc 列 `lg:overflow-y-auto` 与内容列滚动并存不互相抢占高度
- [x] 1.4 `ArticleDetail.vue`：评论列 `<md` 由堆叠全文改为固定高度段（默认 `h-[min(52vh,26rem)]`，注释说明），`md+` 保持现有 sticky 固定高度链（`md:h-[calc(100vh-112px)]`）；确认 `CommentPanel` 的 flex 压缩链（title/editor/actions 固定 + 列表 `overflow-y:auto`）在两种断点下输入框均不滚动
- [x] 1.5 `vue-web-ui/src/layouts/PublicLayout.vue`：footer 按 `route.meta.hideFooter` 条件渲染（`v-if`），注释说明详情页专用
- [x] 1.6 `vue-web-ui/src/router/index.ts`：详情页路由 `meta` 增加 `hideFooter: true`，保持其他页面无该标记（footer 保留）
- [x] 1.7 窄屏（<1024px）抽屉联动校验：toc-toggle 图标按钮在 fixed 容器内仍可用（fixed 定位包含块为视口，z-modal 层级不变），遮罩点击收起逻辑不回归

## 2. 后端：评论删除审计加固

- [x] 2.1 `CommentController.delete`（`spring-cloud-blog`）增加 `@OperationLog(module = "blog/comment", operation = "DELETE_COMMENT")`，让操作人/时间/IP/评论 ID 经现有切面异步落 MongoDB `common_operation_log`
- [x] 2.2 `CommentServiceImpl.deleteComment` 增加 `@Slf4j` 结构化审计日志（INFO，含操作人 userId、目标 commentId、级联删除数量、articleId、累计 ids 集合大小），补齐注解无法覆盖的"级联范围/文章 ID"字段
- [x] 2.3 编译与规范验证：`mvn compile -pl spring-cloud-services/spring-cloud-blog -am`（含 checkstyle）通过；确认 blog 服务已依赖 common-web（@OperationLog 可用）

## 3. 运维：评论数据恢复与计数校准

- [x] 3.1 执行前与用户确认恢复范围（默认全部 33 条软删评论 / 或仅 article_id=1008）
- [x] 3.2 PostgreSQL：`UPDATE blog_comment SET deleted=0 WHERE deleted=1`（按确认范围），验证 `SELECT count(*) WHERE deleted=0` 与列表接口返回一致
- [x] 3.3 Redis：对涉及文章逐个 `SET spring-cloud:blog:comment:count:{articleId}` = 恢复后 APPROVED 计数（**必须**先于 3.4，且不删 key，防止回填 MySQL 旧基线）
- [x] 3.4 MySQL：`UPDATE blog_article SET comments={计数} WHERE id={articleId}` 更新基线（供文章列表/兜底回填展示）

## 4. 回归验证（dev server + 浏览器实测）

- [x] 4.1 宽屏（≥1024px）实测：整页不滚动、toc/内容/评论三区独立滚动、评论输入框固定、无"返回列表"按钮、无页脚
- [x] 4.2 窄屏（<1024px 与 <768px）实测：抽屉切换正常、评论固定高度段内列表滚动且输入框固定、整页禁滚；Home/Search 等其他公开页页脚保留、滚动不受影响
- [x] 4.3 评论链路回归：列表显示恢复后评论（游客视角）→ 登录发评立即可见 → 删除后消失 → 文章评论数与 Redis/PG 计数一致 → MongoDB `common_operation_log` 存在 DELETE_COMMENT 审计记录（含级联数量日志可 grep）