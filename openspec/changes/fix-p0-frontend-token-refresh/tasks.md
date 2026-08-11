# Change E Tasks: fix-p0-frontend-token-refresh

## 待办事项

- [x] T1: 创建 Change E 四件套骨架：.openspec.yaml 关联 project-audit-issues skip_specs=true
- [x] T2: proposal.md 5 章：Why/What Changes/Capabilities/Impact/Non-Goals 填妥
- [x] T3: design.md：Context 4 条 + Goals/Non-Goals + D1~D5 决策 + 三章两拍
- [ ] T4: openspec validate fix-p0-frontend-token-refresh ✅
- [ ] T5: openspec instructions apply --change fix-p0-frontend-token-refresh 确认前端三条红线
- [ ] T6: @sca/types 新增 RefreshTokenDTO 接口（单字段 refreshToken string）
- [ ] T7: @sca/api services/auth.ts 新增 refresh(dto): Promise<LoginVO>，带 skipAuth + skipErrorHandler
- [ ] T8: request.ts import { getRefreshToken, setRefreshToken } from '@sca/utils'
- [ ] T9: request.ts 模块级变量 isRefreshing/refreshPromise/pendingQueue 队列类型声明
- [ ] T10: request.ts error 分支拆分 shouldTryRefresh 判断函数（3 AND 条件 D1）
- [ ] T11: !isRefreshing 分支：发起 refresh，成功 setToken/setRefreshToken + 队列回放成功 + 队列 resolve
- [ ] T12: !isRefreshing 失败分支：clearToken + 队列 reject + 仅调 redirectToLogin 1 次
- [ ] T13: isRefreshing=true 分支：push pendingQueue + 返回 refreshPromise.then 回放原 config
- [ ] T14: 不满足刷新条件：保留原 clearToken + redirectToLogin
- [ ] T15: request.test.ts 新增 T1（并发合并刷新）：5 并发 get → 1 次 /api/auth/refresh 全部 resolve
- [ ] T16: request.test.ts 新增 T2（refresh 失败 21010）：全部 reject，clearToken 1 次，redirect 1 次
- [ ] T17: request.test.ts 新增 T3（被踢 21008 不进刷新）：直接 redirectToLogin 不调用 refresh
- [ ] T18: 前端 pnpm --filter @sca/types build
- [ ] T19: 前端 pnpm --filter @sca/api typecheck
- [ ] T20: 前端 pnpm --filter vue-web-ui typecheck
- [ ] T21: 前端 pnpm lint（@sca/api 规则）
- [ ] T22: vitest run（@sca/api 单测三条 PASS）
- [ ] T23: Git 主代码提交（规范 commit 首行：feat(frontend): [B-P0-03] Token 刷新队列 + 并发合并刷新 + 失败跳登录）
- [ ] T24: checklist B-P0-03 回写 ✅ + 实际工时 + commit hash
- [ ] T25: Git docs 回写提交

## 跨 AI 断点恢复 10 步（5 分钟 工作流）
1. `git log -1` → 确认 HEAD 是否 WIP;
2. `openspec status --change fix-p0-frontend-token-refresh → 读取状态；
3. 打开 checklist 状态 B-P0-03 状态；
4. 读 本 tasks.md 未勾选项；
5. 读 request.ts 当前拦截器;
6. 检查 @sca/utils 是否有 setRefreshToken/getRefreshToken;
7. 单测 request.test.ts 读取;
8. 继续 Tn 从第一个未勾选项；
9. 更新 checklist 更新；
10. Git 提交。
