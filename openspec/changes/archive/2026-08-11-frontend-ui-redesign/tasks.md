## 1. 设计 Token 与主题

- [x] 1.1 在 `vue-web-ui/packages/uno-preset/` 产出设计 token（brand/success/warning/error/info 色板、borderRadius、boxShadow、spacing），导出供 `uno.config.ts` 合并；验收：`pnpm typecheck` 通过，token 名称可在页面原子类中使用
- [x] 1.2 扩展 `@sca/ui/src/index.ts` 的 `themeOverrides` 为完整 common 段（primary/error/warning/success/info + borderRadiusSmall + borderRadius + fontFamily），并补充 Menu/Tag/Input/DataTable/Modal 圆角；验收：`pnpm dev` 启动后组件圆角/主色全局生效
- [x] 1.3 若 uno-preset 尚未初始化，先在根 `uno.config.ts` 内联定义设计 token，并留 TODO 待预设就绪迁移；验收：页面原子类可引用 token 色

## 2. 图标统一

- [x] 2.1 新增 `vue-web-ui/src/components/icons.ts`，统一导出全站功能图标（Add/Menu/Notifications/Search/TimeOutline/EyeOutline/ThumbsUpOutline/StarOutline/ChatbubbleOutline/PersonOutline/LockClosedOutline/ImageOutline 等）；验收：文件存在且仅 re-export `@vicons/ionicons5`
- [x] 2.2 将 `NavBar.vue`、`Login.vue`、`ArticleCard.vue`、`ArticleDetail.vue` 等页面散落的 `@vicons/ionicons5` import 收敛到 `@/components/icons.ts`；验收：`grep -rn "@vicons/ionicons5" src/views src/components` 仅剩 `icons.ts` 与 `icon-map.ts`
- [x] 2.3 核对 `icon-map.ts` 菜单图标 key 与 design.md 图标规范一致，补充缺失 key（如 search）；验收：`pnpm typecheck` 通过

## 3. 布局与通用组件美化

- [x] 3.1 美化 `NavBar.vue`（PublicLayout/DashboardLayout 共用）：搜索框/按钮/头像 hover 态统一，图标走 icons.ts；验收：浏览器走查顶栏 hover 反馈
- [x] 3.2 美化 `SideMenu.vue`：选中项品牌色底（`--brand-bg`）+ 圆角，分组标题样式统一；验收：公开与个人主页菜单选中态一致
- [x] 3.3 美化 `ArticleCard.vue`：阴影改 `--shadow-card`，hover `--shadow-hover` + 上浮 1px，作者/标题 hover 品牌色；验收：首页卡片 hover 提升效果
- [x] 3.4 统一空态与骨架屏：确认各列表页 `n-empty` 描述文案与位置一致；验收：各空态页视觉统一

## 4. 公开前台页面美化

- [x] 4.1 美化首页 `Home.vue`：工具条（标题+排序）样式、卡片流间距统一；验收：浏览器走查首页
- [x] 4.2 美化关注/收藏/历史页（`Follows.vue`/`Favorites.vue`/`History.vue`）：未登录空态+登录引导统一；验收：游客访问三页见统一空态
- [x] 4.3 美化搜索页 `Search.vue`：结果卡片与首页卡片视觉统一，搜索高亮样式迁入全局样式；验收：搜索「测试」高亮可见
- [x] 4.4 美化文章详情页 `ArticleDetail.vue`：teal 主题统一改 indigo（头像底/作者名/目录按钮），目录/评论栏圆角与阴影统一；验收：详情页主色与全站一致
- [x] 4.5 美化作者主页 `users/AuthorProfile.vue`：作者信息卡阴影/统计区样式统一；验收：浏览器走查作者主页

## 5. 登录与消息页美化

- [x] 5.1 美化登录/注册页 `Login.vue`：卡片阴影改 `--shadow-pop`、圆角 `--radius-lg`，图标走 icons.ts；验收：登录/注册切换正常
- [x] 5.2 美化消息通知页 `Messages.vue`：未读/已读底色对比、hover 态、红点样式统一；验收：消息列表未读高亮可见

## 6. dashboard 个人中心页美化

- [x] 6.1 美化个人资料页 `dashboard/Profile.vue`：表单卡片化、保存按钮右下、置灰字段提示统一；验收：资料页保存流程正常
- [x] 6.2 美化修改密码页 `dashboard/Password.vue`：与 Profile 表单卡片风格一致；验收：密码修改校验正常
- [x] 6.3 统一列表型页面（`dashboard/MyArticles.vue`/`Favorites.vue`/`Likes.vue`/`MyComments.vue`/`Follows.vue`/`BrowseHistory.vue`）：行卡片化 + 状态 tag + 操作按钮 + 底部 `n-pagination`；验收：各列表页样式一致、分页可用
- [x] 6.4 美化撰写文章页 `dashboard/Write.vue`：标题/摘要/正文表单卡片化，保存草稿/发布按钮样式统一；验收：草稿与发布流程正常

## 7. dashboard 管理页美化

- [x] 7.1 美化数据统计页 `dashboard/Stats.vue`：统计卡片阴影/大数字/标签统一；验收：统计卡片渲染正常
- [x] 7.2 美化服务器监控页 `dashboard/Monitor.vue`（可延后）：容器白底圆角卡，ECharts 容器样式统一；验收：监控页不报错
- [x] 7.3 美化用户管理/文章审核/评论审核页（`dashboard/UserList.vue`/`ArticleAudit.vue`/`CommentAudit.vue`）：行卡片 + 状态 tag + 操作按钮 + 分页统一；验收：管理列表页样式一致

## 8. 回归与收尾

- [x] 8.1 全量 `grep` 清理残留硬编码色值（`text-teal-*`/`#0d9488`/`#fde68a` 等），统一收口到 token/全局样式；验收：`grep -rn "0d9488\|text-teal" src` 无残留
- [x] 8.2 `pnpm typecheck` + `pnpm build` 通过；验收：构建无类型错误
- [ ] 8.3 浏览器走查关键路径：首页/详情/搜索/登录/dashboard 各页，核对 design.md 路由总表与线框图；验收：视觉一致、路由可达、交互正常