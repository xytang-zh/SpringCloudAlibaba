# 项目全面排查 - 修复任务拆解清单（Tasks）

> 🗓️ **总周期**：约 14 人天，分 5 阶段推进
> 🔗 **对照**：每个任务关联 spec.md 的问题编号，完成后在 issues-checklist.md 打勾
> 🤖 **跨 AI Agent 工作流**：Trae / Codex / Claude Code / Cursor 通用（见附录 §7 跨 Agent 快速上手）

---

## 🌐 附录 7：跨 AI Agent 通用工作流（Trae / Codex / Claude Code / Cursor）

### 7.1 快速开始：任一 Agent 接手时的 5 分钟启动命令

无论您使用哪个 AI 编码助手，**请先在终端执行以下 3 条命令**，获得完整上下文：

```bash
# ① 检查 OpenSpec CLI 可用 + 打印项目上下文（技术栈+规范+红线）
openspec context

# ② 列出当前 specs 与活跃 changes，确认 project-audit-issues 存在且有效
openspec list --specs | Select-String project-audit-issues
openspec validate project-audit-issues   # 预期输出 Specification 'project-audit-issues' is valid

# ③ 打印本 Spec 的 Apply 指令（含本项目红线 Rules + Operations）
#    ：这是后续所有 Change 的 AI 执行前置，Agent 必须先读再动手
openspec instructions apply --change config-explain-gateway-auth-pom 2>&1 | Select-Object -First 40
```

> 💡 **为什么先跑这些？**：`openspec context` 和 `instructions apply` 会把项目的 Java/Vue 技术栈版本（Spring Boot 3.5 / JDK 21 / Vue 3.5 / Naive UI）、跨端契约（雪花 ID String / R<T> 包装）、后端红线（禁止 @Autowired / 禁止 throw RuntimeException / 禁止 catch Exception）、以及 tasks 顺序实施约定**自动注入 AI 上下文**，避免它写出不符合规范的代码。

---

### 7.2 任一 Agent 做修复的 10 步标准流程（固化为肌肉记忆）

按顺序执行，每步不可省略：

| 步骤 | 动作 | 命令 / 做法 | 为什么必须做 |
|------|------|-------------|--------------|
| ① | **定位问题编号** | 从 [issues-checklist.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/issues-checklist.md) 找 ⏳ 未认领的高优编号（如 C-P0-04），点击跳转 spec.md 对应章节 | 先看「技术实现要求 + 验收标准」再动手，避免返工 |
| ② | **读交叉依赖矩阵** | 打开 spec.md 附录 C，确认该编号的 Depends On 都已 ✅；未完成则先在 checklist 标记 ⏸️ Blocked by xxx | 例如 B-P0-03 依赖 C-P1-03，跳过直接写会因无后端接口联调失败 |
| ③ | **创建 OpenSpec Change** | `openspec new change fix-{编号缩写}-{日期} --description "{编号} {简述}" --goal "{当天验收}"`<br>例：`openspec new change fix-p0-cp004-20260811 --description "[C-P0-04] Role/Menu/kickout 权限注解补齐" --goal "4个接口普通用户调必403"` | Change 是后续 apply/status/archive 的实体，必须先建再写代码 |
| ④ | **填充 Change 三件套** | ① `proposal.md`：为什么做（Why）+ 涉及模块（affected modules）+ Non-goals（不做什么）<br>② `design.md`：ASCII 架构图/流程图 + 替代方案取舍（如 A-P0-01 统一布局选方案 A 而非 B 的理由）<br>③ `tasks.md`：拆 ≤2h 粒度的 `- [ ]` 清单，每条任务前缀编号并写**可执行验收命令** | Proposal/Design 是 Claude/Codex 理解您意图的关键；tasks.md 是后面 `openspec status` 统计进度的依据 |
| ⑤ | **生成 enriched instructions 给 AI** | `openspec instructions apply --change <change-name>` ，把输出贴给当前 AI 作为系统提示 / 第一条消息 | 这会带上项目红线 rules、operations 指引、Change 三件套全文、spec.md 对应章节，AI 严格按此执行 |
| ⑥ | **AI 按 tasks 顺序实施** | 每完成 1 条 tasks，将 `- [ ]` 改为 `- [x]`；遇阻塞写 `TODO(Agent名): 阻塞原因` 到下一行 | 按顺序避免依赖循环；tasks 颗粒度细可随时中断交接 |
| ⑦ | **本地执行门禁矩阵** | 按 spec.md 的质量门禁矩阵跑命令：<br>后端：`mvn -T 1C checkstyle:check -pl {模块}` + `mvn test -pl {模块}`<br>前端：`pnpm build` + `pnpm type-check`<br>功能：按 checklist「验证备注」的 curl/jq 脚本逐个断言 | 门禁不过不提交，避免 CI 红 + 下游接手还得修 |
| ⑧ | **写 WIP Commit 提交** | `git add -A ; git commit -m "WIP: [编号] 进度 xx%，剩余 yyy"`；Body 粘贴：① 已完成/未完成清单 ② 门禁通过截图/命令退出码 ③ 下一步 TODO | 这是跨 Agent 交接的「断点快照」；Claude/Trae/Cursor 任一接手都能 git log -1 恢复上下文 |
| ⑨ | **回写 checklist 状态** | 更新 issues-checklist.md 对应行：状态→🔄 处理中 / ✅ 已修复待验，认领人→Agent 名，实际工时→累计小时数，关联 PR/Commit→填 hash | 所有 Agent 共享一个 checklist，改完立即 git push，避免多人冲突 |
| ⑩ | **Archive 收尾** | PR 合并到 main 后：`openspec archive <change-name>`（自动归档到 openspec/changes/archive/YYYY-MM-DD-xxx）；再更新 checklist 对应编号 → 🧪 验证通过 | 归档是 OpenSpec 规范的最后一步，不归档会一直在 openspec list 活跃列表污染视线 |

---

### 7.3 四个主流 AI Agent 的「一键启动 Prompt 模板」

> ⚠️ **直接复制下面的模板 + 改编号即可用**，已内置 OpenSpec 工作流，不用您再重复说明上下文。

#### 🅰️ Trae 启动模板（当前 Agent，推荐作为主控）

```text
请按 OpenSpec spec-driven 流程实施修复：

1. 先执行：
   cd d:\WorkSpace\Projects\sca-fullstack-lab
   openspec context
   openspec validate project-audit-issues
   openspec instructions apply --change config-explain-gateway-auth-pom 2>&1 | Select-Object -First 40

2. 我要修复的问题编号：[C-P0-04]（Role/Menu/kickout 权限注解缺失）
   - 请先打开 openspec/specs/project-audit-issues/spec.md 对应章节读
     "关联设计/规范文件"、"修复实施方案"、"技术实现要求"、"验收标准" 四部分
   - 再打开 checklist 行确认未被认领

3. 按 tasks 标准 10 步：
   openspec new change -> 填 proposal/design/tasks -> instructions apply
   -> 逐条 tasks 实施 -> 门禁 curl/jq 断言 -> WIP commit
   -> 回写 issues-checklist.md
   
4. 严格遵守 openspec/config.yaml 的 rules：
   - 后端禁止 @Autowired 字段注入、禁止 throw new RuntimeException、禁止 catch(Exception)
   - 所有 HTTP 返回必须 R<T> 包装 code=200 成功
   - Git commit 首行格式：fix(system): [C-P0-04] xxx
```

#### 🅱️ Codex / VS Code Cursor 启动模板（基于 OpenSpec CLI + Prompt 注入）

```text
Open Spec Driven Development Task:
Project root: d:\WorkSpace\Projects\sca-fullstack-lab
First run: openspec context ; openspec validate project-audit-issues

=== Fix Issue ID: [A-P0-03] 硬编码颜色 60+ 处替换为设计 Token ===
Read spec:
  file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/spec.md#a-p0-03
Progress baseline:
  file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/issues-checklist.md

=== MUST FOLLOW (Project Rules) ===
- NO @Autowired, USE constructor injection (@RequiredArgsConstructor)
- NO throw new RuntimeException, USE BizException
- NO catch (Exception e)
- Java modules: use parent POM versions ONLY; NO override versions in child POM
- Vue: pnpm ONLY; NEVER npm/yarn
- Commit message: refactor(web): [A-P0-03] replace hex colors with UnoCSS tokens

=== Output Format ===
1. First create change: openspec new change fix-p0-ap003-color-tokenization --description "[A-P0-03] hex -> UnoCSS tokens 60+ places"
2. Fill proposal/design/tasks in the change dir
3. Run commands to show work in progress
4. Update checklist row [A-P0-03] status → In Progress | assignee → Codex | actual_hours → X.X
5. If pause: git commit -m "WIP: [A-P0-03] 40% complete, 32 remaining files"
```

#### 🅲️ Claude Code（Anthropic CLI）启动模板

```text
cd d:\WorkSpace\Projects\sca-fullstack-lab

=== Project Setup (must run first) ===
1. openspec context
2. openspec list --changes
3. openspec instructions apply --change config-explain-gateway-auth-pom | head -60
    ^ This gives you project tech stack + forbidden patterns + task order guidance

=== Issue to fix: [B-P0-01] 动态路由兜底时序竞争 ===
- Spec URL (local file): openspec/specs/project-audit-issues/spec.md#b-p0-01
- Checklist row: openspec/specs/project-audit-issues/issues-checklist.md → B-P0-01 line
- Dependency check first: C-P0 dependencies? (check appendix cross matrix)
- Change name: fix-p0-bp001-dynamic-route-fallback

=== Acceptance (MUST assert via CLI, NOT "I think OK") ===
1. Fresh browser /login → /home/profile 直接打开不白屏
2. 404 /home/nonexistent → NotFound.vue rendered, no redirect loop
3. pnpm build exit 0 && pnpm type-check exit 0

=== Handover artifact (MUST write if you exit early) ===
git add -A && git commit -m "WIP: [B-P0-01] progress 60%: NotFound added, guard retry not yet"
Body: 
  - Completed: NotFound.vue, fallback route point to component
  - Remaining: beforeEach retry logic + unit tests
  - Next step: implement ensureDynamicRoutes retry branch
```

#### 🅳️ 通用 Prompt（丢给任何 AI：Windsurf / Devin / Copilot Workspace）

```text
【项目类型】Monorepo Java 微服务 + Vue3 前端
【规范引擎】OpenSpec spec-driven (CLI 命令: openspec)
【根目录】d:\WorkSpace\Projects\sca-fullstack-lab

【统一前置命令（所有 AI 开工前必跑）】
  openspec context                → 注入技术栈与红线规则
  openspec validate project-audit-issues
  openspec instructions apply --change config-explain-gateway-auth-pom | Select-Object -First 50

【本次目标问题编号】[C-P1-03] Refresh Token 接口缺失
【参考 Spec 章节】file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/spec.md#c-p1-03
【跟踪清单行】openspec/specs/project-audit-issues/issues-checklist.md C-P1-03

【强制工作流】
  (1) 确认 checklist 对应行未被认领；Depends On（见附录交叉依赖矩阵）全已完成
  (2) openspec new change fix-p1-cp013-refresh-token --description "..."
  (3) 写 proposal/design/tasks.md → tasks 中每条 `- [ ]` 前缀 [C-P1-03]
  (4) openspec instructions apply --change fix-p1-cp013-refresh-token → 作为自己的系统提示再动手改代码
  (5) 按 tasks 顺序逐条实现；每完成一条改 `- [x]`
  (6) 门禁：mvn test -pl spring-cloud-auth + curl /refresh-token 断言 jq -e '.code==200' 退出码 0
  (7) WIP commit（未完成也必须提交）+ 更新 checklist 对应行

【提交格式】
  fix(auth): [C-P1-03] 新增 POST /refresh-token 接口
  Body: 见 spec.md#c-p1-03 方案 A；未完成项：refreshToken 黑名单防重放未做
  See openspec/specs/project-audit-issues/spec.md#c-p1-03

【如果中断或未完成】
  - 绝对不要静默退出！必须写 WIP commit + checklist 打回 ⏳ 待处理（未交接视为放弃）
```

---

### 7.4 常见 Agent 兼容注意事项

| 场景 | Trae | Codex/VS Code Cursor | Claude Code | 通用 (Copilot/Windsurf) |
|------|------|----------------------|-------------|--------------------------|
| **openspec CLI 是否可用？** | ✅ 直接在终端执行 | ✅ 通过终端 | ✅ 通过 bash 工具 | ✅ 需确认 Node 环境 |
| **推荐 change 颗粒度** | ≤ 2 人天 / 13 条 P0 分 3-4 Change | 单问题一个 Change | 单编号/子编号一个 Change | 单编号一个 Change |
| **交接断点方式** | WIP commit + checklist 双写 | checklist + PR body | WIP commit body 写进度 | checklist + WIP commit |
| **红线规则注入方式** | 读 CLAUDE.md + openspec/config.yaml + instructions apply | instructions apply 输出复制粘贴 | 首条消息 instructions apply 输出 | 模板 + openspec context |
| **推荐的主控 Agent** | ✅ 主 Agent（本项目首选，因为终端/文档/代码同屏） | 前端模块并行 Codex | 长链路复杂问题（如 B-P0-03 + C-P1-03 联动） | 简单单文件修复 |

---

### 7.5 三文件联动一致性校验（所有 Agent 改完必须自检）

每次改完代码 + 文档后，执行以下一致性检查，**不通过视为未完成**：

```bash
# 检查 1: checklist 关闭数量 == 已 archive change 数量
$expected = (Get-Content openspec/specs/project-audit-issues/issues-checklist.md | Select-String "验证通过").Count
$actual   = (Get-ChildItem openspec/changes/archive/ -Recurse -Filter .openspec.yaml | Measure-Object).Count
# 断言 expected == actual（允许 archive 为 archive 未执行完成的临时差值 ≤ 2）

# 检查 2: checklist 每条已关闭编号 → Git log 能找到对应提交
Get-Content openspec/specs/project-audit-issues/issues-checklist.md | 
  Select-String "\[([ABC]-P[012]-\d{2})\].*验证通过" | 
  ForEach-Object { $_.Matches.Groups[1].Value } |
  ForEach-Object { git log --oneline -5 --grep $_ ; echo "--- $_ done ---" }
# 预期：每个编号都能至少找到 1 条提交（fix: / WIP: 均可）

# 检查 3: openspec 自带校验
openspec doctor   # 输出 OK 无 health warning
```

---

## 🏃 阶段 1：安全紧急日（Day 1，P0 全闭环）

**目标**：当天关闭所有 13 项 P0，消除越权漏洞、动态路由崩溃、缓存一致性窗口、UI 视觉割裂风险。
**预计工时**：4 人天（可多人并行）

---

### 任务 1.1：后端管理接口权限注解补齐 🔥
- **关联问题**：C-P0-04
- **预计工时**：0.5 人天
- **执行人**：后端工程师（System/Auth 模块）
- **执行步骤**：
  1. [ ] RoleController.java 全部 5 个接口加 `@SaCheckPermission("system:role:manage")`
  2. [ ] MenuController.java 写接口（POST/PUT/DELETE）加 `@SaCheckPermission("system:menu:manage")`，读接口加 `@SaCheckLogin`
  3. [ ] AuthController.kickout() 加 `@SaCheckRole("super_admin")` 或超管权限
  4. [ ] UserController.kickout() 补充 `@SaCheckRole("super_admin")` 限制
  5. [ ] 全量 grep 所有 Controller，扫描无权限注解的写接口，补漏
- **自测用例**：
  - 普通登录用户（非超管）POST `/api/system/role` 返回业务码 403，不产生数据变更
  - 普通用户调用 kickout 踢 super_admin → 403

---

### 任务 1.2：前端用户管理删除二次确认修复
- **关联问题**：B-P0-04 + A-P0-04（顺带推广 shortcut）
- **预计工时**：0.2 人天
- **执行人**：前端工程师（System 模块）
- **执行步骤**：
  1. [ ] UserList.vue 的 NPopconfirm 修正：删除按钮放 default slot，`@positive-click` 触发删除
  2. [ ] 或改用 `useDialog` 弹出二次确认窗，文案「确认删除用户 XXX？该操作不可撤销」
- **自测用例**：
  - 点击删除按钮 → 先弹确认框 → 点取消不执行、点确认执行删除

---

### 任务 1.3：Dubbo 调用 4 处统一兜底改造
- **关联问题**：C-P0-03
- **预计工时**：0.5 人天
- **执行人**：后端工程师（Blog 模块）
- **执行步骤**：
  1. [ ] 所有 `@DubboReference` 统一加 `check=false, timeout=3000, retries=0, version="1.0.0"`
  2. [ ] NotificationServiceImpl.notify() → socialRpc 失败 try-catch，仅记 WARN，不中断发通知
  3. [ ] FollowServiceImpl.requireUser() / getProfile() / resolveUsers() → RPC 失败降级返回空列表+本地兜底字段
- **自测用例**：
  - 停掉 spring-cloud-system，请求关注列表接口 → 返回空数组 200（非 500）

---

### 任务 1.4：缓存一致性（权限 + 文章列表）主动失效
- **关联问题**：C-P0-02
- **预计工时**：1 人天
- **执行人**：后端工程师（全模块）
- **执行步骤**：
  1. [ ] UserServiceImpl.update/delete/changeStatus → 操作成功后 `DELETE spring-cloud:auth:user:roles:{id}` 和 `perms:{id}`
  2. [ ] UserRpcService 新增 `invalidatePermissionCache(Long userId)` 供踢人登出场景调用
  3. [ ] ArticleServiceImpl.create/update/delete → 事务提交后 `articleListCache.invalidateAll()`
  4. [ ] 新增枚举缓存失效：角色变更后相关用户的权限缓存批量失效（用户量 < 1 万可全量扫）
- **自测用例**：
  - 修改用户角色后，该用户下一次接口调用权限立即生效，不等 30 分钟 TTL

---

### 任务 1.5：前端动态路由兜底逻辑修复
- **关联问题**：B-P0-01、B-P0-02
- **预计工时**：0.5 人天
- **执行人**：前端工程师（Router 层）
- **执行步骤**：
  1. [ ] 新建 NotFound.vue 公开风格 404 页（返回首页按钮）
  2. [ ] 兜底路由 `/:pathMatch(.*)*` 改渲染 NotFound，不再 redirect: '/'
  3. [ ] beforeEach 守卫：访问 `/home/*` 且路由未注册 → `await ensureDynamicRoutes()` 后 `next({...to, replace:true})` 重匹配
  4. [ ] 菜单拉取失败场景：redirect 兜底改为公开首页 `/`，不指向不存在的子路由
- **自测用例**：
  - 未登录输 `/home/profile` → 登录后**正确落回 profile**，不丢失目标
  - 访问 `/home/xyz-not-exist` → 渲染 404，无重定向循环

---

### 任务 1.6：布局系统视觉割裂 & 双卡片修复
- **关联问题**：A-P0-01、A-P0-02
- **预计工时**：0.8 人天
- **执行人**：前端工程师（Layouts）
- **执行步骤**：
  1. [ ] Home.vue 的 meta.layout 由 DefaultLayout 改为 PublicLayout
  2. [ ] 适配 Home.vue 样式是否依赖 DefaultLayout 的 padding，如冲突则调整
  3. [ ] DashboardLayout 外层 n-card 改 bordered=false，内层页面 n-card 保留 bordered=true
  4. [ ] 删除 DashboardLayout 空 style 块
  5. [ ] Write.vue（noCard 页）验证无边框后视觉仍正常，必要时加占位 class
- **自测用例**：
  - 首页点进搜索/详情 → 顶栏不跳变
  - Profile ↔ Write 切换 → 卡片厚度无视觉突变

---

### 任务 1.7：request.ts 跳登录改用 Router + 设计 Token 推广
- **关联问题**：B-P0-05、A-P0-04
- **预计工时**：0.5 人天
- **执行人**：前端工程师（API 层 & 样式层）
- **执行步骤**：
  1. [ ] request.ts `redirectToLogin`：通过事件总线 EventEmitter 或外部注入的 router 实例 → `router.push('/login?redirect=' + encodeURIComponent(location.pathname))`，禁止 `window.location.href`
  2. [ ] 全项目搜索替换标题场景：`text-xl font-semibold text-text1` → 用 shortcut `page-title`；`text-base font-semibold text-text2` → `section-title`
  3. [ ] ArticleCard/消息卡片等列表卡片场景推广 `card-hover` shortcut
- **自测用例**：
  - Token 过期在 `/home/profile` 触发跳登录 → 登录后回 profile，且整页不刷新（SPA 状态保留）
  - shortcut card / page-title 至少各在 5 个页面生效

---

**阶段 1 结束检查点**：🔴 P0 关闭率 100%（13/13），冒烟测试首页→详情→登录→后台全流程无 P0 故障。

---

## 🧱 阶段 2-5：标准迭代任务清单（P1 + P2）

> 每个任务与 Checklist 一一对应，以下给出任务分组和执行顺序建议。

---

### 阶段 2：架构解耦 & Token 体系（Day 2-3，P1 前半段）

| 任务编号 | 关联问题 | 标题 | 工时 | 执行人建议 | 关键交付 |
|----------|----------|------|------|-----------|----------|
| T2-1 | C-P0-01 | Auth 去 System 库直连，新建 Dubbo 接口 UserRpcService | 2d | 后端（System+Auth） | UserRpcService 两个新方法 + 跨库 SQL 删除 |
| T2-2 | C-P1-03 + B-P0-03 | 前后端 Refresh Token 机制闭环 | 2d | 后端（Auth）+ 前端（Request） | 无感刷新不掉线 |
| T2-3 | C-P1-04 + 工具类新增 | 封装 RedisOperator，全项目替换裸 RedisTemplate 调用 | 1d | 后端（全模块） | 新工具类 + 5 处替换 |
| T2-4 | A-P1-03 + A-P0-03 前置 | 补充功能色/字体/字号/zIndex/断点 设计 Token | 0.5d | 前端（UnoPreset） | designTokens 扩展 5 类 |
| T2-5 | B-P0-03 依赖 | request.ts 刷新令牌队列实现（isRefreshing+队列） | 0.5d | 前端（Request） | 刷新期间请求排队不 401 |

**阶段 2 结束检查点**：前后端会话无感刷新可用；Auth 数据源独立无 system 库依赖。

---

### 阶段 3：性能 & 网关 & 鉴权加固（Day 4-5，P1 后半段）

| 任务编号 | 关联问题 | 标题 | 工时 | 执行人建议 |
|----------|----------|------|------|-----------|
| T3-1 | C-P1-01 | Follow N+1 批量聚合查询 | 0.5d | 后端（Blog） |
| T3-2 | C-P1-02 | 网关 TraceId/Path/Log 改为 GlobalFilter | 0.5d | 后端（Gateway） |
| T3-3 | C-P1-05 | MenuController.myMenus 替换为 StpUtil 鉴权 | 0.2d | 后端（System） |
| T3-4 | C-P1-06 | GlobalExceptionHandler 补 6 类异常 + 错误码映射 | 0.5d | 后端（Common-Web） |
| T3-5 | B-P1 系列 11 项全量修复 | 见 spec.md B 部分 | 2.5d | 前端（全模块） |
| T3-6 | A-P1 系列 6 项 + A-P0-03 替换 | 卡片/按钮/分页 + 全量 hex→Token 替换 | 2d | 前端（样式） |

**阶段 3 结束检查点**：🟠 P1 关闭率 ≥ 90%（24/27）。

---

### 阶段 4：样式收口 & Markdown 主题化（Day 6-8）

| 任务编号 | 关联问题 | 标题 | 工时 |
|----------|----------|------|------|
| T4-1 | A-P1-04 | ArticleMarkdown.vue 抽取 CSS 变量绑定 Token，支持暗黑模式 | 1.5d |
| T4-2 | A-P1-05 | typography h1/h2/h3/body/caption 字号阶梯统一 | 0.5d |
| T4-3 | A-P0-03 收尾 | CommentPanel/TocNav 最后一批硬编码替换 | 0.5d |
| T4-4 | A-P1-02 + 清理 | 9 处 !important 迁移 themeOverrides.Button | 0.5d |
| T4-5 | B-P2-01 ~ B-P2-08 | 功能类 P2 前 8 项 | 2d |

---

### 阶段 5：P2 长尾 + 回归测试 + 文档更新（Day 9-14）

| 任务编号 | 关联问题 | 标题 | 工时 |
|----------|----------|------|------|
| T5-1 | C-P2 系列前 8 项 | 网关白名单修正 / SaAuth 过期静默降级 / Dubbo version / 风控互通 / 限流超时 / Mongo 错误码 / 在线用户计数优化 / 专栏空实现 | 3d |
| T5-2 | A-P2 系列 5 项 + B-P2 系列后 7 项 | 样式/功能长尾项逐项闭环 | 3d |
| T5-3 | 回归测试 | 响应式断点 1024/768 + 缓存降级 + 限流 + WS 重连上限 | 2d |
| T5-4 | 文档收尾 | 更新本 spec/issues-checklist/tasks 三文件，所有问题状态改已关闭；生成回归测试报告 | 1d |

---

## 🔬 质量门禁（每个 PR 合入前必过）

1. **前端**：`pnpm type-check` 通过、`pnpm build` 构建产物无错误（关键页面不白屏）
2. **后端**：`mvn test` 单元测试通过、启动 4 个服务健康检查 `UP`、Nacos 注册正常
3. **链路**：Gateway → Auth → System → Blog 依次 curl 过，traceId 贯穿日志
4. **安全**：P0 越权场景 curl 回归（普通用户访问管理接口必 403）
5. **样式**：5 个核心页面截图对比基线（允许 2px 以内色差值）

---

## 🚦 问题状态流转要求

1. 认领：更新 checklist「状态→处理中」+「认领人→自己」
2. PR 创建：更新「关联 PR」贴 URL
3. PR 合并：更新「解决版本→commit hash」+「状态→已修复待验」
4. 验收通过：更新「状态→验证通过」+「实际工时」+ 「验收通过→☑️」
5. 版本发布后：状态→「已关闭」，可在备注记录 release tag

---

*文档路径：`openspec/specs/project-audit-issues/tasks.md`*
*配套使用：spec.md（方案） + issues-checklist.md（每日进度） + tasks.md（执行指引）*
