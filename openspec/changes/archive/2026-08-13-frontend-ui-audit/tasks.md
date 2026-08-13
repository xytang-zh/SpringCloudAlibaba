## 1. 交互修复（spec: frontend-interaction-polish）

- [x] 1.1 新增 `src/utils/navigation.ts`：`navigateBack(router, fallbackPath)`（history.length>1 则 back，否则 replace fallback）
- [x] 1.2 `ArticleDetail.vue`「返回列表」改用 navigateBack（直链/新标签打开时兜底跳首页）；`NotFound.vue`「返回上一页」同样处理
- [x] 1.3 `ArticleCard.vue`：模块级 `Map<articleId, boolean>` 记录本会话赞/藏态，点赞/收藏切换激活图标（ThumbsUp/Star 激活色 `--color-like`），保持 CAS 锁与失败回滚，注释说明「列表无权威态、刷新后重置属预期」
- [x] 1.4 `home/Follows.vue`：用户卡头像/昵称可点击进入 `/users/{id}`；卡片增加关注管理操作（following Tab「取消关注」/ followers Tab「回关」），复用 `userApi.toggleFollow`，带防重入与失败提示，成功后更新卡片计数
- [x] 1.5 `article/MyArticles.vue`：toggleFeature/toggleHide 增加 CAS 防重入锁（对齐 ArticleCard 模式），请求期间按钮 loading
- [x] 1.6 `Search.vue`：文章/评论结果卡片打开方式统一为 `window.open(url, '_blank')`（与首页卡片一致）
- [x] 1.7 `Messages.vue` + `home/History.vue`：迁移 `useInfiniteScroll` 无限滚动（移除「加载更多」按钮，保留追加/空态/「没有更多」文案）；`Home.vue` changeSort 后 `window.scrollTo({top:0, behavior:'smooth'})` 回顶

## 2. 暗色适配补漏（spec: frontend-visual-design）

- [x] 2.1 `article/Write.vue`：md-editor-v3 绑定 `:theme="isDark ? 'dark' : 'light'"`（引入 `@/hooks/useTheme` 的 isDark），验证深色下编辑器与预览区背景/文字随主题
- [x] 2.2 `monitor/Monitor.vue`：VChart 绑定 `:theme="isDark ? 'dark' : undefined"`，验证暗色下坐标轴/网格/提示框可读
- [x] 2.3 `TocNav.vue`：目录项支持 h1-h6 层级缩进（h3+ 递进缩进档位，按 level 增加 padding-left），h2 编号逻辑保持不变

## 3. 视觉残留收敛（spec: frontend-visual-design + public-browse）

- [x] 3.1 `packages/uno-preset`：语义字号档新增 `text-display`（72px，404 专用）
- [x] 3.2 `NotFound.vue`：`text-7xl → text-display`；`Stats.vue`：`text-3xl → text-h1`；`users/AuthorProfile.vue`：`text-2xl → text-h2`；`ArticleDetail.vue`：scoped `1.9rem` → 语义类/token（按 design D6 取值并注释）
- [x] 3.3 `ArticleDetail.vue` 窄屏目录抽屉：补背景遮罩点击收起（可点区域闭环），或等价的可感知关闭入口
- [x] 3.4 `NavBar.vue`：窄屏（<768px）收纳——搜索框收缩/次要图标隐藏或换行，保证站名/搜索/登录入口可用不溢出
- [x] 3.5 `ArticleMarkdown.vue`：markdown-it image 规则附加 `loading="lazy"`，DOMPurify ALLOWED_ATTR 增加 `loading`
- [x] 3.6 `users/AuthorProfile.vue`：信息卡文章数由 `list.length`（已加载）改为后端总数（`total`），不随滚动变化
- [x] 3.7 全站 gRPC 检索确认无 `text-2xl|text-3xl|text-7xl` 等裸字号类与 scoped 裸 font-size 残留

## 4. 验收与回归

- [x] 4.1 交互走查：直链详情页点返回→回首页；404 直链返回→回首页；关注列表头像可点进作者主页；卡片点赞即时高亮且失败回滚；精选/隐藏连点只发一次请求
- [x] 4.2 暗色走查：深色下写作页编辑器、监控图表、目录抽屉无白底/低对比残留
- [x] 4.3 统一滚动走查：历史/消息页触底自动加载，「没有更多」显示正常；首页排序切换后回顶
- [x] 4.4 浅色回归：改造不改变浅色态既有观感（字号近似项 ≤2px 偏差除外）
- [x] 4.5 `pnpm typecheck` + `pnpm build` 通过；不引入新依赖