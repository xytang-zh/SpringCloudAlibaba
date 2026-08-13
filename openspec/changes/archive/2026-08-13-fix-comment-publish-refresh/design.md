## Context

现状链路（详见 proposal.md - Why）：

- 后端 `CommentService.pageByArticle` 按 `create_time` **升序**分页（`CommentServiceImpl.java` L91 `orderByAsc`），第一页永远是最旧评论，新评论落在最后一页
- 前端 `CommentPanel.vue` 发表/回复成功后调用 `load()` 重置第一页，但重置结果不含新评论
- `load(true)`（加载更多）用 `Math.ceil(comments.length / PAGE_SIZE) + 1` 由已加载条数推算页码
- 契约与结构约束：评论平铺存储（`parentId=0` 为一级），前端 `grouped` computed 按 `parentId` 归集渲染；分页出参 `PageResult` 含 `page`/`hasNext`；`createComment`/`replyComment` 均返回完整 `CommentVO`（后端 `toVO` 补全点赞数/时间等展示字段）；雪花 ID 为 string

## Goals / Non-Goals

**Goals:**

- 发表/回复成功后新评论立即出现在列表可见位置（一级评论在 roots 顶部、回复在所属父评论回复区顶部）
- 保留用户已加载的翻页内容，不整表重置
- 乐观插入后继续翻页不重复、不遗漏

**Non-Goals:**

- 不改评论接口契约（路径/入参/出参），不新增接口
- 不动管理端 `/comments/manage` 与我的评论 `/comments/my` 的排序行为
- 不引入审核、置顶、排序切换等新交互
- 不做评论数实时推送（超出本问题范围）

## Decisions

### D1: 后端排序反转——`create_time` 升序 → 降序

新评论时间最新，倒序下必为第一页第一条，发表后刷新第一页即见；"加载更多"语义变成"取更早评论"，与主流社区（掘金/知乎）一致。

- **替代方案 A**：保持升序，前端提交后定位到最后一页 → 交互怪异（页面跳到底部），且评论多时不可行
- **替代方案 B**：接口支持 `orderBy` 参数 + 前端提交后传自定义排序 → 需契约扩展，为单点需求过度设计
- 选定 D1：仅 1 行排序改动 + 注释更新，收益最大

### D2: 前端发表/回复成功后乐观插入返回的 `CommentVO`，不再整表 `load()` 重置

```
提交前:  comments = [第1页10条(最新→旧)], total=60
提交后:  comments = [unshift(新VO), 第1页10条], total=61
                                   └─ 二级回复经 grouped 自动归集到父评论回复区顶部
```

一级评论 `unshift` 到 `comments.value` 头部 → `grouped.roots` 顶部（最新在前，与降序一致）；二级回复同样 `unshift` 头部 → `grouped.replies[parentId]` 头部，显示在父评论回复区顶部。`total.value + 1` 保持"已加载数 < 总数"分页语义。

- **替代方案**：提交后继续 `await load()` 重置第一页 → 代码简单，但①打断用户已加载的翻页内容；②回复场景下父评论可能已被翻出第一页（如用户加载了 2 页后回复第 11 条的评论），重置后父评论与新回复同时"消失"，用户困惑。D2 一并解决这两个问题

### D3: "加载更多"改为服务端分页游标 + 按 id 去重

乐观插入使 `comments.length` ≠ 服务端已加载数，`Math.ceil(length / PAGE_SIZE) + 1` 推算页码会漂移（如插入 1 条后 10 条已加载应请求第 2 页，公式给出第 3 页 → 漏页）。改为：

```
load(append):
  page = append ? nextPage.value : 1
  data = pageComments(articleId, { page, size: PAGE_SIZE })
  comments = append ? dedupe([...comments, ...data.records]) : data.records
  total = data.total
  nextPage = data.hasNext ? data.page + 1 : 0   // 0 表示无更多
```

`dedupe` 按 `id` 过滤已在列表中的项（降序分页 + 乐观插入存在滑窗重叠的可能，去重兜底防重复）。`hasMore` 判断改为 `nextPage > 0`（`comments.length < total` 在乐观插入后恒成立，失去判别意义）。

- **替代方案**：维护独立 `loadedCount` 变量只随 `load(append)` 增长 → 多一处易失同步的状态；游标直接复用服务端 `page`/`hasNext`（契约已在 CLAUDE.md §8.4 声明），无新增状态

## Risks / Trade-offs

- **列表默认顺序反转（旧→新变新→旧）** → 属本变更 spec 声明的行为变更；对存量用户是体验预期变化，无数据影响
- **乐观插入与后端数据瞬时不一致**（如他人在间隙删除了该评论）→ 插入内容来自接口返回值而非本地拼装；删除/整表重载路径依然以服务端为准
- **游标依赖 `PageResult.page/hasNext`** → 契约已固定；若后端分页实现变更导致 `page` 语义偏移，仅影响"加载更多"（去重兜底保证不重复，最坏表现为少翻转一次）
- **排序反转影响 ES 评论索引/计数逻辑** → 不涉及：ES 增量同步按 id 游标，评论数按 Redis 计数，均与列表排序无关

## Migration Plan

- 无表结构、配置、契约变更
- 后端排序单点改动，可独立回滚（升序一行还原）
- 前后端一同随 PR 提交；验证路径：发表一级评论 → 顶部立即可见；对第 N 页评论回复 → 回复显示在该评论下且列表不重置；连续"加载更多"不重不漏