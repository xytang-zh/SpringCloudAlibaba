# Tasks: Fix P0 Frontend Layouts & Route Guards (Change C)

**任务 1：基础骨架（Todo c1 完成）
- [x] 1.1 mkdir openspec/changes/fix-p0-frontend-layouts/
- [x] 1.2 创建 .openspec.yaml（skip_specs=true + specs + goal）
- [x] 1.3 proposal.md（7 条问题 + Blocked 2 条声明

**任务 2：设计（Todo c2 进行中）
- [x] 2.1 design.md（Context + Goals/Non-Goals + 4 Decisions + 三章两拍脚本
- [x] 2.2 tasks.md（本文件

**任务 3：OpenSpec 门禁
- [ ] 3.1 openspec validate fix-p0-frontend-layouts
- [ ] 3.2 openspec instructions apply fix-p0-frontend-layouts（拉取 config.yaml 红线）
- [ ] 3.3 openspec status fix-p0-frontend-layouts → 3/3 artifacts 完成

**任务 4：A-P0-01 + A-P0-02 + A-P0-04（布局 3 项）
- [ ] 4.1 删除 src/layouts/DefaultLayout.vue（A-P0-01：先 grep 全仓默认）
  - [ ] 4.1.1 `git grep -n DefaultLayout --include="*.{vue,ts}"` 0 项命中
- [ ] 4.2 DashboardLayout.vue 清理
  - [ ] 4.2.1 删 L76 空 `<style scoped lang="scss"></style>` 块（A-P0-02）
  - [ ] 4.2.2 L2 外层 `bg-gray-50` → `bg-page`；L17 侧栏 `border-gray-100` → `border-neutral`
- [ ] 4.3 A-P0-04 Shortcuts 替换（4 组）
  - [ ] 4.3.1 所有 `text-xl font-semibold text-text1` → `page-title`（grep 基线 + 替换后 0 项）
  - [ ] 4.3.2所有 `text-base font-semibold text-text2` → `section-title`
  - [ ] 4.3.3 `bg-card rounded-lg border border-neutral shadow-card → `card`
  - [ ] 4.3.4 所有 hover 组合 `transition-all duration-200 hover:...` → `card-hover`
- [ ] 4.4 pnpm typecheck（A-P0 通过门禁

**任务 5：B-P0-01 + B-P0-02（路由兜底 2 项同改 ensureDynamicRoutes
- [ ] 5.1 新建 src/views/NotFound.vue（PublicLayout 风格：404 + 文案 + 返回首页按钮 + 5s replace）
- [ ] 5.2 router/index.ts 改兜底路由 `redirect '/' → component NotFound
- [ ] 5.3 ensureDynamicRoutes + beforeEach 守卫重写
  - [ ] 5.3.1 /home/xxx 未注册 → await ensureDynamicRoutes
  - [ ] 5.3.2 fetchMenus 成功但空菜单 → 兜底挂静态 profile 子路由
  - [ ] 5.3.3 fetchMenus 抛错 → 兜底挂静态 profile 子路由 + menus_error=1 标记
  - [ ] 5.3.4 重新匹配 replace: true（历史无死循环）
- [ ] 5.4 ensureDynamicRoutes 幂等 + 失败次数标记（_dynRouteFailOnce）
- [ ] 5.5 pnpm typecheck + pnpm lint 通过
- [ ] 5.6 5 条 B-P0-01 验收逐条通过 + 2 条 B-P0-02 验收：
  - [ ] 未登录访问 /home/profile → 跳登录，登录后回跳
  - [ ] 已登录刷新 /home/profile → 直接进入
  - [ ] /home/not-exist → NotFound
  - [ ] /abc-not-found → NotFound
  - [ ] 回退不会回到 NotFound（replace）

**任务 6：B-P0-05 SPA 登录跳转
- [ ] 6.1 request.ts 新增 redirectFn + registerRedirectHandler 导出（对齐现有 registerMessageHandler 架构）
- [ ] 6.2 redirectToLogin 改调用 redirectFn 注入回调；fallback window.location
- [ ] 6.3 应用启动 main.ts 注入 `registerRedirectHandler((p) => router.push(path)
- [ ] 6.4 NavBar.vue:L220 handleLogout 改 `window.location='/'` → router.push('/')
- [ ] 6.5 DashboardLayout.vue:L73 handleLogout → router.push('/')
- [ ] 6.6 pnpm typecheck + pnpm lint 通过；手动验证：
  - [ ] 会话过期跳转 /login?redirect=... 无 window.location 触发（DevTools Network 验证保留 Pinia 状态）

**任务 7：质量门禁（统一
- [ ] 7.1 `pnpm typecheck`（全局 TypeScript 通过
- [ ] 7.2 `pnpm lint`（ESLint 通过；无未使用变量）
- [ ] 7.3 pnpm build（前端生产构建，无警告）
- [ ] 7.4 @sca/api 单测：`cd packages/api ; pnpm test -- --run（request 测试通过）

**任务 8：Git 规范提交 + checklist 回写
- [ ] 8.1 主代码提交：`feat(frontend): [A-P0-01/02/04][B-P0-01/02/05] 布局统一 / 动态路由兜底 / SPA 跳转 无刷新` 提交
  - [ ] 8.1.1 Body 逐条引用 spec.md 锚点
  - [ ] 8.1.2 Blocked 2 项说明未做原因
- [ ] 8.2 回写 issues-checklist.md 6 行：A-P0-01 / A-P0-02 / A-P0-04 / B-P0-01 / B-P0-02 / B-P0-05（状态 ✅ 已修复待验 + 真实 commit hash + 实际工时
- [ ] 8.3 docs 回写提交：`docs(project-audit-issues): [A-P0-01~02~04][B-P0-01~02~05] 回写 Change C checklist`

---

**Blocked 暂缓 2 项（不完成后（Todo追加提醒：
- ⏸️ B-P0-03 Token 刷新 → 依赖 Checklist C-P1-03（后端 RefreshToken 端点 ⏳ 待处理，完成后单独启 "fix-p0-token-refresh"（Todo c1-c8 重复流程）
- ⏸️ A-P0-03 硬编码 Token 化 → 依赖 Checklist A-P1-03（功能色 Token 定义 ⏳ 待处理，完成后 Change "fix-a-p0-03-color-tokens"）

---

**通用跨 AI 断点恢复 10 步自检工作流（对齐 project-audit-issues spec.md 附录 7）：
1. 打开 openspec/specs/project-audit-issues/spec.md + issues-checklist.md 首 2 页
2. 查 checklist 认领（⏳ 待处理 / 🔄 处理中 行
3. openspec context（本目录 TODO（当前 Change C = fix-p0-frontend-layouts 四件套）
4. 本文件 tasks.md → 找未勾选项（[ ] 下一条未勾 ）
5. 勾完 开始勾 Git status 确认 已勾 提交
6. 勾本文件（本 tasks.md）
7. 勾 quality gate：pnpm typecheck + pnpm lint
8. Git 规范提交 main （main 分支）
9. 更新 checklist hash 回写
10. docs commit 提交结束。
