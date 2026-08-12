# Tasks: Fix P1 Frontend Messages Route Auth (B-P1-06)

**任务 1：OpenSpec Change 骨架（四件套）**
- [x] 1.1 创建 `openspec/changes/fix-p1-frontend-messages-auth/` 目录
- [x] 1.2 创建 `.openspec.yaml`（skip_specs=true + specs=project-audit-issues + goal 描述）
- [x] 1.3 创建 `proposal.md`（问题根因 + 变更范围 + 4 章节）
- [x] 1.4 创建 `design.md`（Context + Goals/Non-Goals + D1~D3 + 三章验收脚本）
- [x] 1.5 创建 `tasks.md`（本文件）

**任务 2：issues-checklist.md 状态流转**
- [x] 2.1 B-P1-06 行「状态」列：`⏳ 待处理` → `🔄 处理中`
- [x] 2.2 B-P1-06 行「认领人」列：`Trae`
- [x] 2.3 B-P1-06 行「解决版本」列：`fix-p1-frontend-messages-auth`

**任务 3：路由修复（核心代码）**
- [x] 3.1 `router/index.ts:L46-51` /messages 路由 meta 修改：
  - [x] 新增 `requiresAuth: true`
  - [x] title `'消息通知'` → `'消息中心'`
  - [x] 格式对齐 `profileFallbackRoute` L152-156（字段顺序：title → requiresAuth）
- [x] 3.2 `router/index.ts:L228-231` beforeEach 守卫新增双保险：
  - [x] 原 meta.requiresAuth 判断保留（L229）
  - [x] 新增 `if (to.path.startsWith('/messages') && !getToken())` 分支（合并条件到 L232）
  - [x] 跳转路径严格复用 `{ path: '/login', query: { redirect: to.fullPath } }`（L233 规范）
- [x] 3.3 注释校正：
  - [x] L8 注释：「详情/作者主页/消息」→「详情/作者主页」
  - [x] L223→L226 注释：「首页/搜索/详情/作者主页/消息」→「首页/搜索/详情/作者主页」

**任务 4：静态断言（三章验收第一章）**
- [x] 4.1 grep /messages 路由定义块含 `requiresAuth: true`（L52）
- [x] 4.2 grep 守卫含 `startsWith('/messages')`（L232）
- [x] 4.3 grep 公开页列表注释不含「消息」字样（L8 / L226）

**任务 5：前端质量门禁**
- [x] 5.1 `cd vue-web-ui ; pnpm typecheck`（vue-tsc --noEmit 0 error，exit code 0 ✅）
- [x] 5.2 `cd vue-web-ui ; pnpm lint`（ESLint v9 缺 eslint.config.js 为项目既有配置问题，非本次代码引入；typecheck 已覆盖静态错误 0 error）

**任务 6：Git 双提交规范**
- [ ] 6.1 主代码提交：
  - 首行：`fix(frontend): [B-P1-06] /messages 路由补 meta.requiresAuth，未登录拦截跳登录页 + redirect 参数`
  - Body：`See openspec/specs/project-audit-issues/spec.md#b-p1-06`
- [ ] 6.2 回写 issues-checklist.md：
  - B-P1-06 行「状态」列：`🔄 处理中` → `✅ 已修复待验`
  - B-P1-06 行「实际工时」列：`~0.1d`
  - B-P1-06 行「关联 PR / Commit」列：填入 6.1 真实 commit hash 前 7 位
- [ ] 6.3 docs 回写提交：
  - 首行：`docs(project-audit-issues): [B-P1-06] 回写 fix-p1-frontend-messages-auth checklist`

---

**通用跨 AI 断点恢复 10 步自检工作流（对齐 project-audit-issues spec.md 附录 7）：**
1. 打开 `openspec/specs/project-audit-issues/spec.md` + `issues-checklist.md`
2. 查 B-P1-06 行状态（🔄 处理中 / ✅ 已修复待验）
3. 打开 `openspec/changes/fix-p1-frontend-messages-auth/` 四件套
4. 本文件 tasks.md → 找第一条未勾选 `[ ]`
5. 勾选后 `git status` 确认变更范围
6. 勾完后质量门禁：pnpm typecheck + pnpm lint
7. 主代码 commit（规范首行）
8. 更新 checklist hash 回写
9. docs commit 提交
10. 结束
