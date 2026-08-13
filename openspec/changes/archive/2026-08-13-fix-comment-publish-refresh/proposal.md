## Why

评论审核环节早已移除（后端创建即置 `APPROVED`），但 `GET /articles/{articleId}/comments` 按 `create_time` **升序**分页（`CommentServiceImpl#pageByArticle` L91 `orderByAsc`），第一页永远是最旧的 10 条；前端发表成功后刷新第一页（`CommentPanel.vue` submitComment/submitReply 的 `await load()`），刚发的评论落在最后一页，用户看不到自己发布的评论，必须手动翻页或刷新多次才能发现。`blog-detail-page` 规格「评论区交互」已声明"评论发表后 SHALL 立即在列表可见（无审核环节）"，当前实现未达标。

## What Changes

- **后端排序反转**：文章评论分页由 `create_time` 升序改为**降序（最新在前）**，第一页即最新评论，发表后刷新必然可见；"加载更多"向后翻页取更早评论
- **前端发表后乐观插入**：发表/回复成功后用接口返回的 `CommentVO` 直接插入列表顶部（一级评论进 roots 顶部、二级回复按 parentId 归集到所属评论回复区顶部）并 `total + 1`，不再整列表重置刷新，保留用户已加载的翻页内容
- **前端加载更多改为分页游标**：不再依据"已加载条数 ÷ 页大小"推算页码（乐观插入后该计算会漂移），改用后端分页结果中的 `page`/`hasNext` 递进下一页，并做按 id 去重，防乐观插入与后端数据重叠
- **规格文案同步**：`comment-postgres` 中 `blog_comment.status` 字段旧文案"审核状态：1=待审核 2=已审核…"过时，修正为"创建即对外可见（无审核环节），保留枚举值兼容存量数据"

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `blog-detail-page`: 「评论区交互」要求补强——对外展示的评论列表按发布时间倒序排列（最新在前），发表/回复成功后评论立即出现在列表可见位置（顶部），且不打断已加载内容
- `comment-postgres`: `blog_comment.status` 字段语义由"审核状态"修正为"展示状态（创建即 APPROVED，无审核环节）"，与现状实现一致

## Impact

- **后端**：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/.../service/impl/CommentServiceImpl.java`（`pageByArticle` 排序 1 行 + 注释）
- **前端**：`vue-web-ui/src/components/CommentPanel.vue`（submitComment / submitReply 乐观插入、load() 分页游标 + 去重）
- **接口**：无接口变更、无契约变更、无新增依赖
- **行为变更**：文章详情页评论列表默认顺序由"旧→新"变为"新→旧"（管理端 `/comments/manage` 与我的评论 `/comments/my` 排序不受影响）
- **风险**：第 1 页展示内容随排序反转变化属预期；乐观插入仅在前端缓存态生效，下一次整表加载时以后端数据为准（按 id 去重保证不重复）