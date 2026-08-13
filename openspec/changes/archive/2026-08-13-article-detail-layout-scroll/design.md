## Context

需求背景见 proposal.md。当前实现事实：

- **布局层**：`PublicLayout.vue` 为 `min-h-screen flex flex-col p-2.5 gap-2.5`（上下左右 10px padding、10px gap），含 `NavBar`（`h-14`=56px、`sticky top-2.5`）、`main`（`flex-1`，内含 `n-card`）与 `footer`（"Sca 博客 · 企业级一体化智能管理平台示例"）。
- **详情页现状**：`ArticleDetail.vue` 根容器 `pt-4 px-4 pb-12 md:pt-6 md:px-8 md:pb-16`，三栏 grid（toc 抽屉 / 内容列 / 评论列）；内容列可无限增高 → 整页滚动；评论列 md+ 已 `md:sticky md:top-[88px] md:h-[calc(100vh-112px)] md:flex md:flex-col`，`CommentPanel` 已具备"输入区固定 + 列表 `overflow-y:auto`"的 flex 压缩骨架（`height:100%`）。
- **评论不显示根因（已实证）**：PG `blog_comment` 表 33 条评论全部 `deleted=1`（逻辑删除），`pageByArticle` 经 `@TableLogic` 自动加 `deleted=0` 过滤后返回空；删除行为无任何审计（`CommentController.delete` 未加 `@OperationLog`），无法追溯；Redis 评论数计数（文章 1008 = 4）与 PG 可见数（0）不一致。
- **可复用能力**：`@OperationLog`（`com.xytang.common.web.log.annotation`）已存在，切面异步写 MongoDB `common_operation_log`（操作人 userId/IP/时间/requestParams），`spring-cloud-blog` 已依赖 common-web + common-mongo。

## Goals / Non-Goals

**Goals:**
- 详情页整页禁滚：文案内容区（含 toc）与评论区各自独立滚动，评论输入框固定不滚动
- 删除"返回列表"按钮；详情页不显示公共页脚
- 恢复被软删的评论数据并校准计数；删除评论行为可审计（人/时间/范围可追溯）
- 改动仅限详情页相关文件与评论删除链路，不触碰其他公开页

**Non-Goals:**
- 不改 PublicLayout 对非详情页的影响（Home/Search 等保持现状、页脚保留）
- 不做软删恢复/回收站能力；不改评论与文章 API 契约
- 不引入前端滚动库（如 OverlayScrollbars），原生滚动

## Decisions

### D1：详情页用 fixed 视口层实现整页禁滚，不动布局层

`ArticleDetail` 根容器改为 `position: fixed`，`left/top/right/bottom` 对齐 PublicLayout 内容留白（`left-2.5 right-2.5 top-[66px] bottom-2.5`，66px = 10px padding + 56px NavBar），`overflow-hidden`；脱离文档流后 `main` 高度塌缩，页面整体高度不再超出视口 → 整页禁滚达成，且**不修改布局层任何页面行为**。

- 替代方案 A：布局层按路由给详情页加 `h-screen overflow-hidden` 类 —— 布局层感知具体页面，耦合。
- 替代方案 B：CSS 变量全高 flex 链路（NavBar 高度/内边距变量化）—— 侵入 global.css/uno-preset，改动面大、变量易漂移。
- 选 fixed：详情页自包含、影响面最小。代价是 fixed 层与塌缩的 n-card 背景可能存在观感差异 → 由实现补偿（fixed 层补 `bg-card rounded-lg border` 类对齐卡片观感）。

**fixed 层内部结构**（继承现有三栏 grid 骨架）：
- toc 抽屉（<lg fixed 抽屉保留，lg 回流为第一列）：自身 `lg:overflow-y-auto` 已具备
- 内容列（middle）：`min-h-0 overflow-y-auto`（新增强制滚动）
- 评论列（right）：md+ 保持 `sticky/flex flex-col` 固定高度链；<md 由"堆叠全文"改为**固定高度段**（如 `h-[min(52vh,26rem)]`），内部仍是"输入区固定 + 列表滚动"
- 删除内容区顶部"← 返回列表"按钮（模板行整段移除）

### D2：页脚隐藏走路由 meta

`router/index.ts` 详情页路由 `meta.hideFooter: true`；`PublicLayout` 用 `route.meta.hideFooter` 条件渲染 footer。其他页面不受影响。替代方案（详情页内做 margin 抵消）脆弱，不选。

### D3：评论数据恢复 + 计数校准（一次性运维）

数据恢复与计数校准时序（防止回写任务覆盖）：

1. PG：`UPDATE blog_comment SET deleted=0 WHERE deleted=1`（恢复全部可见，或按用户确认范围）
2. Redis：将`spring-cloud:blog:comment:count:{articleId}` SET 为恢复后的 APPROVED 计数（避免走"MySQL 基线回填"得到旧值）
3. MySQL：`UPDATE blog_article SET comments={计数} WHERE id={articleId}`（供兜底回填与文章列表展示）

> 不经 `DEL`/回填路径，是因为 MySQL `blog_article.comments` 基线是旧的（4≠33），DEL 会回填错误基线。

### D4：删除审计 = @OperationLog（Controller 层）+ 结构化日志（Service 层）

- `CommentController.delete` 加 `@OperationLog(module="blog/comment", operation="DELETE_COMMENT")`：切面自动落 MongoDB `common_operation_log`（操作人/时间/IP/请求参数=评论 ID）
- `CommentServiceImpl.deleteComment` 加 `@Slf4j` 结构化审计日志：操作人 ID、目标评论 ID、级联删除数量、文章 ID（spec 要求的"级联范围"字段，注解无法覆盖）
- 两者叠加满足 spec 全部字段；不新增表/字段（PG 表不加 delete_by/delete_at，避免建表脚本变更）

## Risks / Trade-offs

- **fixed 层与页面留白/卡片观感**：fixed 层脱离文档流后 n-card 塌缩，可能出现背景差异 → 实现时 fixed 层复刻 n-card 外观（bg-card/rounded-lg/border）并在 5173 实测对齐
- **移动端浏览器地址栏动态高度**：fixed + 100vh 在移动端地址栏收起时底部可能超出 → 学习项目接受；若实测明显，容器可用 `100dvh` 兜底（Chrome 108+）
- **计数校准时序**：若先改 MySQL 再改 Redis，回写 job 可能覆盖 Redis=基数 → 严格按 D3 顺序（PG → Redis → MySQL）
- **审计日志异步落库**：@OperationLog 异步写 MongoDB，Mongo 不可用时不阻断业务（有本地日志兜底），可追溯性以 MongoDB 为准
- **删除链路回归**：BFS 级联删除在数据恢复前后行为一致，回归验证以"新建 → 列表可见 → 删除 → 列表消失"为准

## Migration Plan

1. 前端：ArticleDetail 布局改造 + PublicLayout footer 条件渲染 + 路由 meta —— 纯前端改动，dev server 热更新即可验证
2. 后端：Controller 注解 + Service 审计日志 —— 重编译 blog 服务
3. 数据恢复（D3）在代码就绪后执行，随后按 spec 场景回归验证（游客可见列表、删除后消失、操作日志可查）

## Open Questions

- 数据恢复范围：当前 33 条软删评论是否全部恢复，还是仅恢复某文章（article_id=1008）？默认恢复全部（personal 学习数据），用户可在 apply 阶段确认。
- 移动端评论静态高度段比例（`h-[min(52vh,26rem)]` 为默认值）可在实现时按观感微调，不影响规范。