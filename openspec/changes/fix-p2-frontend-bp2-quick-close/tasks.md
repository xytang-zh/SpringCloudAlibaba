# Change N1 Tasks: fix-p2-frontend-bp2-quick-close

## 10 步断点恢复流程

- [x] T1 读 spec.md 对应章节（B-P2-04~15 索引）+ 读 issues-checklist.md 目标行状态（7 行均 ⏳）
- [x] T2 建 openspec/changes/fix-p2-frontend-bp2-quick-close 四件套骨架
- [x] T3 openspec validate fix-p2-frontend-bp2-quick-close --type change 必须 Validated
- [x] T4 探查：Drafts/MyArticles/Monitor/Search/NavBar/DashboardLayout/useInfiniteScroll/useWebSocket/9 处分页锚点已收集（design.md Context）
- [x] T5 写代码：
  - [x] T5.1 【B-P2-04】Drafts.vue + MyArticles.vue 删除按钮包 `<n-popconfirm>`，确认回调内删除 + success/fail 处理
  - [x] T5.2 【B-P2-05】Monitor.vue `watch(() => activeTab.value)` 切到 alerts 且 `!alertsLoaded` 时 `loadAlerts()`
  - [x] T5.3 【B-P2-06】Search.vue 空关键字分支显示「请输入关键字开始搜索」
  - [x] T5.4 【B-P2-10】NavBar.vue + DashboardLayout.vue handleLogout 补 `window.scrollTo(0, 0)`
  - [x] T5.5 【B-P2-12】useInfiniteScroll.ts 阈值 80 → 300
  - [x] T5.6 【B-P2-13】useWebSocket.ts 加 MAX_RETRY_ATTEMPTS=8 + 401 帧停重连
  - [x] T5.7 【B-P2-15】9 处分页 @update:page 加 `p >= 1` guard（Manage/OperationLog/UserList 函数内 clamp）
- [x] T6 红线自检：grep `: any` 0、裸 `catch {}` 0（须带注释）、新增色值 0；改动文件列表核对
- [x] T7 质量门禁：`pnpm typecheck` 0 error + `pnpm build` 成功
- [x] T8 验收：三章静态断言全过（grep 5 项）；两拍手测：删除确认/WS 停重连
- [x] T9 Git 双提交：主代码 commit 64f8f2c → checklist 7 行回写 ✅ → docs commit 624e4c1
- [x] T10 输出交付报告：commit pair (64f8f2c, 624e4c1) / 15 文件 / 门禁通过 / 失败项 []

## 跨 Agent 断点恢复

1. openspec status 看 tasks 未勾项（从最小 T 序号继续）
2. 代码未完成 → 从 T5.x 对应子项继续；已完成 → T9 双提交
3. 注意与 N2 的冲突文件：NavBar.vue（A-P1-05 字号）、DashboardLayout.vue（A-P2-04 核查），提交时用 `git add <file>` 精确选择
4. 门禁失败先修单文件，不强行提交