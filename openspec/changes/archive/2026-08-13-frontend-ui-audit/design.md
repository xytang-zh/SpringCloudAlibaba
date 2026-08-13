## Context

前端现状（上一轮 frontend-ui-refine 已落地明暗双主题与 token 体系）：样式双通道（uno-preset CSS 变量 + `@sca/ui` 双套 themeOverrides）已就位，暗色覆盖了页面底色/组件/登录渐变/搜索高亮/代码块；但第三方内容组件（md-editor-v3、ECharts）仍是固定浅色，未接主题。交互层以功能正确为主，存在若干「点击无反应」断点与全站并发/反馈细节缺口。本次变更全部在 `vue-web-ui/src` 应用层与 `packages/uno-preset` 内完成，不触碰后端契约（列表接口 `ArticleVO` 无 `liked/favorited` 字段为此前契约既定事实，本轮以前端本地态解决）。

## Goals / Non-Goals

**Goals:**
- 消灭全部「点击无反应」断点（返回兜底、可点击区域补齐、点赞视觉反馈）
- 暗色档全覆盖第三方内容组件（md-editor、ECharts）
- 全站内容流列表加载交互统一为无限滚动
- 视觉残留（裸字号类/scoped 裸值）清零，保持明暗双档不受影响

**Non-Goals:**
- 不改后端接口与数据契约（CommentVO 缺 authorId、ArticleVO 列表缺 liked/favorited 均以本地态/展示降级解决）
- 不做完整移动端适配（仅顶栏窄屏收纳）
- 不引入新依赖（ECharts 暗色用内置 theme，md-editor 用内置 theme 属性）

## Decisions

### D1：返回按钮兜底——「有历史 back，无历史跳首页」统一收口

新增共享工具 `navigateBack(router, fallbackPath='/')`（放 `src/utils/navigation.ts`）：`window.history.length > 1` 时 `router.back()`，否则 `router.replace(fallbackPath)`。文章详情（fallback='/'）、404 页「返回上一页」复用，逻辑单点。

**理由**：`router.back()` 在直链/新标签打开时静默无反应是最典型的交互断点；历史检测无成本且行为可预期。
**备选**：改造前直接 `router.push('/')`——丢掉了正常场景的后退语义，否。

### D2：ArticleCard 点赞/收藏本地乐观态 —— 不依赖后端回写的高亮

列表卡片新增模块级 `reactive(new Map<string, boolean>)`（本组件模块级共享，跨卡片联动）记录「本会话内已赞/已藏」：点赞时立即写入并与数字 +1 联动，图标用 `ThumbsUp/Star`（激活色 `--color-like`）vs `ThumbsUpOutline/StarOutline`；接口返回对象含权威值则收敛，失败回滚并 `message` 提示。初始无 liked 字段 → 全部未高亮，刷新后重置（注释说明）。

**理由**：后端列表接口无 liked 字段、详情接口有——这是既定契约；本地态让「点击→反馈」闭环成立，是最小改动路径。
**备选**：改后端列表接口加 liked/favorited——跨端契约变更，超出本轮「纯前端」范围，否。

### D3：关注/粉丝列表可点击 + 可管理关注关系

`Follows.vue` 用户卡头像/昵称绑定 `@click → /users/{id}`（与 ArticleCard 作者区一致）；卡片右侧新增关注按钮：followers Tab 下展示「回关」（未回关时）/「互相关注」状态，following Tab 下「取消关注」；点击走 `userApi.toggleFollow` 后本地更新列表与计数，带防重入锁与失败提示。

**理由**：视觉上可点击的账号卡却无行为是最直接的反模式；作者主页已有 toggleFollow 先例可复用。
**备选**：仅做可点击不做关注管理——列表页无法管理关系，功能缺口仍在，否。

### D4：第三方组件暗色接入——「组件自带 theme + 随 isDark 动态绑定」

- `Write.vue`：md-editor-v3 提供 `theme` prop，`appearance` 支持跟随；绑定 `:theme="isDark ? 'dark' : 'light'"`（md-editor-v3 导出 `md-editor-v3/lib/preview.css` 的深色样式随主题 prop 生效），并从 `@/hooks/useTheme` 引入 `isDark`。
- `Monitor.vue`：ECharts 实例传 `theme` 通过 VChart 的 `:theme="isDark ? 'dark' : undefined"`（ECharts 内置 dark 主题），tooltip/axis 文字随主题切换；曲线色板保留品牌色系（series 颜色不动，避免双通道冲突）。

**理由**：两个库都内置主题支持，零依赖接入；与 App.vue 的 `n-config-provider` 同一个 `isDark` 源，杜绝「页面暗了组件还是白」的半吊子状态。
**备选**：手动覆盖 CSS 变量换肤——md-editor 内部样式深色需逐个变量覆盖，脆弱且维护成本高，否。

### D5：内容流列表加载交互统一为无限滚动

`Messages.vue`、`History.vue`（浏览历史）从「加载更多」按钮迁移到 `useInfiniteScroll`（与首页/搜索/作者主页同款）：窗口滚动触底自动加载，移除按钮；保留每页追加与空态。消息页因列表较短保留「加载中/没有更多」文案档位一致。

**理由**：`useInfiniteScroll` 已成熟且被四个页面复用，迁移成本低；统一交互消除割裂感。s
**备选**：把首页等改为「加载更多」按钮——用户体验倒退（多一次点击），否。

### D6：语义字号收敛——新增 display 档 + 近似复用

- `packages/uno-preset` 语义字号档新增 `text-display: 72px`（404 大标题专用，`NotFound.vue text-7xl → text-display`）；
- `Stats.vue` 数字 `text-3xl(30px) → text-h1(32px)`（视觉差 ≤2px，沿用 frontend-ui-refine D6 先例「偏差 >2px 才保留裸值」）；`AuthorProfile.vue text-2xl(24px) → text-h2(24px)`（完全等价）；
- 详情页标题 scoped `font-size: 1.9rem → var(--font-size-h2)`（24px 视觉缩水 4%？不成——1.9rem=30.4px。改为新增中间档 `text-title-lg: 31px`？过度。定案：新增语义档 `text-h1-ext` 或复用 `text-h1(32px)` 近似 1.9rem→32px（+1.6px，视觉差异可接受，注释记录）。定案取 text-h1 近似。

统一以「视觉等价或 ≤2px 偏差」为验收，偏差 >2px 的档位按上述先例进 token。

**理由**：规格要求语义字号零残留；全部有 token 归属后明暗/缩放全局可控。
**备选**：保留裸值并豁免——规格自相矛盾，否。

### D7：Home 排序切换回顶 + 图片懒加载

- `Home.vue changeSort` 在 `reset()+loadMore()` 后补 `window.scrollTo({top:0, behavior:'smooth'})`：排序在列表中间切换时用户应回到新列表顶部；
- `ArticleMarkdown.vue`：DOMPurify `ALLOWED_ATTR` 增加 `loading`，`markdown-it` image 渲染规则扩展为自动附加 `loading="lazy"`（配合 `referrerpolicy` 不涉及）。

**理由**：排序切换后停留原滚动位置会让用户误以为没切换成功（无变化反馈）；懒加载是长文性能基线，零成本。
**备选**：无实质替代。

## Risks / Trade-offs

- **[卡片点赞高亮仅会话内有效]** 列表卡片本地态刷新后重置 → 与详情页权威态可能短暂不一致 → D2 注释明确「刷新后重置属预期」，详情页仍以接口权威字段为准；全站一致性以 spec 场景「乐观更新与响应一致」验收
- **[md-editor/ECharts 暗色样式与既有覆盖冲突]** 第三方深色样式可能与我们 token 底色有细微出入 → 以「组件底色与页面卡片一致（±1 档内）」为验收，偏差 >1 档的截图记录并微调 `themeOverrides`/preview 定制
- **[无限滚动迁移影响历史/消息页交互]** 触底自动加载在多数据下会持续拉取 → 沿用现有 `pageInfo.hasNext` 终止条件与「没有更多」文案，行为等价仅入口变化

## Migration Plan

纯前端变更：实施顺序 = interaction-polish（D1-D3、D7 交互项）→ 暗色接入（D4）→ 视觉收敛（D6）→ 统一滚动（D5）→ `pnpm typecheck` + `pnpm build` + 逐页走查。回滚：按 git 提交整体回退，无 DB/接口牵连。

## Open Questions

无（D1-D7 已覆盖全部 spec 场景的落地路径）。