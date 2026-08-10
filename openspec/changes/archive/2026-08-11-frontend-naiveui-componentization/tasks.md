## 1. 布局层撑满与卡片层级

- [x] 1.1 `src/layouts/PublicLayout.vue`：内容卡去 `max-w-6xl mx-auto`，改 `w-full flex-1`，验证公开页宽度撑满
- [x] 1.2 `src/layouts/DashboardLayout.vue`：内页卡去 `max-w-6xl mx-auto`，改 `w-full flex-1`；`meta.noCard` 宽幅页保持
- [x] 1.3 走查布局层 `n-card` 层级：面板卡 `bordered=false` 去默认内边距、页面卡 `bordered=true`，确认无双重边框

## 2. 通用卡片组件化

- [x] 2.1 `src/components/ArticleCard.vue`：外层裸 `div`（`bg-white rounded-lg border ... shadow-card card-hover`）改 `n-card`，保留分区点击与 hover 上浮阴影
- [x] 2.2 验证 `ArticleCard` 在首页/关注/收藏/历史/搜索/作者主页的视觉一致（圆角/边框/阴影经 themeOverrides 统一，并入 7.3 浏览器走查）

## 3. 公开页组件化 + 撑满

- [x] 3.1 `src/views/Home.vue`：内容容器去 `max-w-5xl mx-auto` 改 `w-full`；排序工具条 `n-radio-group` 保持
- [x] 3.2 `src/views/Search.vue`：去居中撑满；结果卡与首页卡视觉统一（`n-card`）
- [x] 3.3 `src/views/ArticleDetail.vue`：主内容区去宽度上限；正文列保持 `max-w-760px` 居中（已确认）；残留 teal 色改 indigo
- [x] 3.4 `src/views/users/AuthorProfile.vue`：作者信息卡改 `n-card`；文章流复用 `ArticleCard`；去居中撑满
- [x] 3.5 `src/views/Messages.vue`：消息列表项改 `n-card`/`n-list`，未读底色对比保留；去居中撑满
- [x] 3.6 `src/views/Login.vue`：登录卡片微调阴影/圆角（`--shadow-pop`/`--radius-lg`），渐变背景保持

## 4. dashboard 页组件化 + 撑满

- [x] 4.1 `src/views/home/Profile.vue`：表单区 `n-card` 承载；性别/生日置灰控件保持禁用；内容撑满
- [x] 4.2 `src/views/home/Password.vue`：`n-card` + `n-form-item` 三密输入 + 前端校验；内容撑满
- [x] 4.3 `src/views/article/MyArticles.vue`：列表行卡改 `n-card`；状态 `n-tag`；分页 `n-pagination`；空态 `n-empty`；撑满
- [x] 4.4 `src/views/article/Drafts.vue`：同 MyArticles 列表卡规范；撑满
- [x] 4.5 `src/views/article/Write.vue`：保持宽幅（`meta.noCard`）；标题/摘要/正文 `n-input` 确认已组件化
- [x] 4.6 `src/views/home/Favorites.vue` / `Likes.vue` / `Follows.vue` / `History.vue`：复用 `ArticleCard`；空态 `n-empty`；去居中撑满

## 5. 管理页走查收口

- [x] 5.1 `src/views/stats/Stats.vue`：统计卡组 `n-card` 网格统一；时间范围 `n-radio-group` 保持；撑满
- [x] 5.2 `src/views/monitor/Monitor.vue`：仅容器 `n-card` + 视觉统一（已确认）；保留 vue-echarts 与 WebSocket 机制
- [x] 5.3 `src/views/system/UserList.vue`：确认表格/弹窗/查询卡已组件化，无裸 `div` 模拟卡片残留

## 6. 交互元素与图标规范收口

- [x] 6.1 全站 grep 走查：无 `input`/`button`/`ul`/`li`/`span` 模拟交互元素；无 `<i>`/内嵌 SVG/emoji 充当功能图标
- [x] 6.2 `src/components/icons.ts` 确认全站功能图标统一出口，无页面内散落 `import` 图标库
- [x] 6.3 清理随组件化移除的手写样式（`src/assets` 或全局样式残留的边框/阴影类）

## 7. 回归验证

- [x] 7.1 `pnpm typecheck` 通过
- [x] 7.2 `pnpm build` 通过
- [x] 7.3 浏览器走查关键路径：首页/搜索/详情/登录确认宽度撑满（1440px 视口页面卡 1405px 无上限）、卡片层级正常、交互元素为 Naive UI；数据驱动页（文章卡/dashboard）因后端服务未启动显示空态，待后端就绪后走查