## Why

对前端全部页面逐页走查后发现：多处「点击后无反馈/无反应」的交互断点（详情页返回按钮在无历史时失效、关注列表卡片不可点击、卡片点赞后无高亮反馈）、暗色主题仍有漏网（md-editor 写作页、ECharts 图表固定浅色）、以及一批跨页面的细节不一致（裸字号类残留、分页/加载更多风格分裂、作者主页文章数失真）。这些是 frontend-ui-refine（主题）落地后的第二轮质量打磨，纯前端、不动契约。

## What Changes

- **交互修复（重点：点击必有反馈）**：文章详情/404「返回」在无浏览器历史时兜底跳首页而非静默无反应；关注/粉丝列表卡片可点击进入作者主页；文章卡片点赞/收藏改为本地乐观高亮（点赞后图标即时激活，无需后端回写）；我的文章精选/隐藏按钮加防连点锁；搜索卡片打开方式统一为与首页一致
- **暗色适配补漏**：md-editor-v3 编辑器与 ECharts 图表接入当前主题（深色档不再白底刺眼）
- **视觉细节收敛**：收敛裸字号类残留（`text-3xl`/`text-7xl`/`text-2xl`、详情页标题 1.9rem、目录 h4/h5 缩进）；作者主页文章数改为显示总数而非「已加载条数」；NavBar 窄屏收纳
- **交互风格统一**：历史/消息页「加载更多」与首页「无限滚动」二选一收口（统一为无限滚动，全站列表页一致）
- 全程**不涉及后端接口变更**

## Capabilities

### New Capabilities

- `frontend-interaction-polish`: 交互反馈质量——点击必有反应或提示（无历史后退兜底、可点击区域补全）、乐观更新视觉反馈、防连点并发锁、列表加载风格统一

### Modified Capabilities

- `frontend-visual-design`: 暗色档覆盖扩展（md-editor/ECharts 双端接入主题）、窄屏响应式约束（NavBar 收纳）、裸字号/层级残留收敛（目录 h4/h5 缩进）
- `public-browse`: 公开浏览交互一致性——搜索结果卡片打开方式与首页对齐、作者主页统计展示修正

## Impact

- **模块**（均在 `vue-web-ui/` 内，纯前端）：
  - `src/components/`：`ArticleCard.vue`（点赞高亮）、`NavBar.vue`（窄屏收纳）、`TocNav.vue`（h4/h5 缩进）、`ArticleMarkdown.vue`（图片懒加载）
  - `src/views/`：`ArticleDetail.vue`（返回兜底、标题字号）、`NotFound.vue`（返回兜底）、`Search.vue`（打开方式）、`home/Follows.vue`（可点击+关注按钮）、`home/History.vue`/`Messages.vue`（无限滚动统一）、`article/MyArticles.vue`（防重入）、`article/Write.vue`（暗色）、`monitor/Monitor.vue`（图表暗色）、`users/AuthorProfile.vue`（文章数=总数）、`stats/Stats.vue`（字号收敛）
- **接口**：无后端接口变更；不新增依赖
- **风险**：卡片点赞高亮为本地态（列表接口无 liked 字段），刷新后回到未高亮属预期（注释说明）；暗色接入回归面集中在写作页与监控图表