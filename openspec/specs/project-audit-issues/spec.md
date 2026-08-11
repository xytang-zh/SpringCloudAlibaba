# 项目全面排查 - 问题汇总与修复跟踪文档

---

## Purpose

定义 2026-08-11 全量代码排查（基准提交 2bd0d94）后 65 项待修复问题的**统一契约**与**全链路验收标准**：覆盖前端样式优化、前端功能修复、后端链路完善三大模块；规范跨 AI Agent（Trae/Codex/Claude Code/Cursor）协同推进时的**问题编号、优先级、修复顺序、状态流转、质量门禁、验收方式**；作为后续 `openspec new change` 创建执行批次、`openspec instructions apply` 驱动实施、`openspec archive` 收尾归档的**上游 Spec**，确保任一 Agent 在任一时刻接手时都能基于同一套契约独立推进，不产生漂移返工。

本 Spec SHALL 与配套文件 [issues-checklist.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/issues-checklist.md)（进度跟踪）、[tasks.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/tasks.md)（14 天任务拆解）、[.openspec.yaml](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/.openspec.yaml)（元数据）联合使用；三者任一方发生变更 SHALL 同步更新另外两方，禁止信息分叉。

## Requirements

### Requirement: 问题编号与三大模块分类永久稳定

系统 SHALL 为全量 65 项问题分配**永久、不可变、可跨 Agent 引用**的编号体系：`{模块前缀}-{优先级}-{序号}`，其中模块前缀 `A` = 前端样式优化、`B` = 前端功能修复、`C` = 后端链路完善，优先级 `P0` = 当天修复（13 项）/`P1` = 本周修复（27 项）/`P2` = 后续迭代（25 项）。任一 Agent 在提交变更、撰写 PR、更新 checklist 时 SHALL 直接使用该编号引用问题，禁止使用自造编号或中文描述缩写。

#### Scenario: 编号在 Git Commit 消息中正确引用

- **WHEN** 任一开发者提交某问题修复的代码
- **THEN** Git 提交首行格式 SHALL 为 `{type}({scope}): [{编号}] 简要描述`，如 `fix(system): [C-P0-04] 为 Role/Menu/kickout 接口补 Sa-Token 权限注解`
- **AND** 提交 Body SHALL 引用 spec.md 对应问题章节锚点（如 `See spec.md#c-p0-04`）

#### Scenario: 编号在 issues-checklist.md 中状态一致

- **WHEN** 某 Agent 将某问题从「待处理」更新为「处理中」
- **THEN** 对应编号的 checklist 行「状态」列 SHALL 唯一由该 Agent 写入 `🔄 处理中` 并加 `认领人`
- **AND** 任何其他 Agent 接手时 SHALL 先 `git pull` 获取最新 checklist，禁止抢占已被认领的行

#### Scenario: 编号在 Change tasks.md 中可追溯

- **WHEN** 通过 `openspec new change` 创建某批次修复 Change（如 `fix-p0-security-20260811`）
- **THEN** 该 Change 下的 tasks.md 中每条任务 SHALL 在描述前缀带对应编号，如 `- [ ] [C-P0-04] RoleController 全接口加 @SaCheckPermission("system:role:manage")`

---

### Requirement: 修复实施优先级与批次划分 SHALL 严格遵守

系统 SHALL 按「P0 全闭环 → P1 分模块 → P2 长尾」的顺序推进，**禁止在 P0 未完成时先改 P1/P2**。批次划分 SHALL 对齐 tasks.md 附录的 5 阶段：阶段 1 安全紧急日（P0 全 13 项）、阶段 2-3 架构与 Token、阶段 4-5 P1/P2 收尾。每个 Change 的颗粒度 SHALL ≤ 2 人天，禁止跨阶段合并为巨型 Change。

#### Scenario: P0 未闭环时尝试推进 P1

- **WHEN** 某 Agent 在 P0 问题（13 项）未全部在 checklist 标记为「验证通过」时准备实施 P1
- **THEN** 系统（执行前自检）SHALL 拒绝该计划并打印：`ABORT: 13 P0 issues remain, see openspec/specs/project-audit-issues/issues-checklist.md "汇总统计看板"`
- **AND** 该 Agent SHALL 立即回退到优先执行 P0 未闭环项

#### Scenario: Change 颗粒度超过 2 人天被拒绝归档

- **WHEN** 某 Change 的 tasks.md 汇总工时 ≥ 3 人天，尝试 `openspec archive`
- **THEN** 归档前手动检查 SHALL 被拒绝，提示 `拆分 Change：建议按 P0/模块/依赖拆多个 <2d 小 Change 分别归档`

#### Scenario: 前端样式 Token 批次依赖先补后替换

- **WHEN** 实施 A-P0-03（硬编码批量替换）前
- **THEN** SHALL 先完成 A-P1-03（补充功能色/字号/zIndex/断点 Token）并在 checklist 标记为已验证，再执行批量替换，禁止无目标 Token 时硬替换导致编译期 class 不存在

---

### Requirement: 每条问题的验收标准 SHALL 满足「执行-断言」两拍验证

本 spec 中每个问题章节的「验收标准」SHALL 至少包含 1 条**可自动执行的断言**（CLI 命令 / HTTP curl / SQL 断言 / 截图对比），禁止仅描述「看起来 OK」。跨 Agent 接手时 SHALL 优先重复运行同一组断言判断状态，不允许不同 Agent 使用不同验收标准导致同一问题反复开关。

#### Scenario: 后端权限问题用 curl 自动化断言

- **WHEN** 验证 C-P0-04（RoleController 写接口越权被拒）
- **THEN** 验收 SHALL 执行：`TOKEN=$(curl -s ... /login | jq -r .data.tokenValue) ; curl -s -X POST -H "Authorization: Bearer $TOKEN" /api/system/role | jq -e '.code == 403'` 退出码为 0
- **AND** 该 curl 命令 SHALL 粘贴在 checklist 的「验证备注」列，后续任何 Agent 回归时复制粘贴即可

#### Scenario: 前端样式一致性用截图 diff 断言

- **WHEN** 验证 A-P0-01（首页/搜索页顶栏视觉一致）
- **THEN** 验收 SHALL 提供两张 Playwright/Cypress 截图（首页顶栏 + 搜索页顶栏），使用 pixelmatch 断言像素差异阈值 ≤ 2%，并将 diff 图附在 PR 评论

#### Scenario: 缓存一致性用 Redis CLI + DB SQL 双断言

- **WHEN** 验证 C-P0-02（角色变更后权限缓存立即失效）
- **THEN** 验收 SHALL 按步骤：① 修改用户角色前读 Redis `HGETALL spring-cloud:auth:user:perms:{id}` 缓存；② 调 PUT /api/system/user/{id} 变更角色；③ 立即再次读同一 Redis Key，断言 `(spring-redis-cli EXISTS key) == 0`；④ 该用户下一次请求接口，断言权限列表与新角色一致（DB SQL JOIN 核对）

---

### Requirement: 跨 AI Agent 协同的「交接契约」SHALL 统一

任一 Agent 暂停工作（会话关闭、放弃、失败）时，SHALL 按以下 4 步写入交接信息，**保证下一位接手 Agent 在 5 分钟内恢复上下文**：
1. 更新 [issues-checklist.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/issues-checklist.md)：已认领问题改状态、填实际工时、贴 PR/Commit Hash；
2. 已创建但未合并的 PR，SHALL 在 PR 顶部描述写 `#[编号] 进度 xx%，剩余：xxx；下一步：yyy`；
3. 已创建未 apply 完的 Change（openspec/changes/xxx），在 tasks.md 中 `- [ ]` 未勾的项下面追加 `TODO(AgentName): yyy`；
4. 生成一条 `WIP: ` 开头的 Commit（即便未完成），Commit Body 附以上 1-3 信息快照。

#### Scenario: Trae 会话中断，Codex 半小时后接手

- **WHEN** Codex 打开项目，从 `git log -1` 看到一条 `WIP: [B-P0-03] Token 刷新队列，进度 60%`
- **THEN** Codex SHALL 能在 5 分钟内：① 找到 checklist 中 B-P0-03 行状态 = 「🔄 处理中」且「实际工时 = 0.4d」；② 找到 PR #123 描述，明确「已完成：后端 /refresh-token 接口；未完成：前端 request.ts 刷新令牌队列 + 并发锁；下一步：写刷新队列单测 + 过期并发 401 回放测试」；③ 继续未完成部分，不产生重复劳动

#### Scenario: 交接缺 WIP Commit 被接手 Agent 打回

- **WHEN** 某新 Agent 接手，检测到 checklist 存在「🔄 处理中」但无对应 WIP Commit/PR 链接
- **THEN** 新 Agent SHALL 先在群/文档备注「打回：该认领人未写交接契约，视为已放弃」，清空认领人并改回「⏳ 待处理」，再重新认领

---

### Requirement: OpenSpec CLI 驱动的 Change 工作流 SHALL 固化

任何问题的实施 SHALL 通过 `openspec` 命令驱动，禁止「先写代码再补文档」。标准流程固定为：
`openspec new change` → 写 proposal/design/tasks → `openspec validate <change-name>` 通过 → `openspec instructions apply --change <name>` 给 AI 执行 → `openspec status` 确认 tasks 全 ✅ → 提 PR → 合 PR → `openspec archive <change-name>` → 同步更新本 spec 的 checklist 对应编号为 ✅。

#### Scenario: 创建一个最小可用的 P0 修复 Change

- **WHEN** 用 Trae 启动 C-P0-04 的单独 Change
- **THEN** 命令序列 SHALL 为：`cd {repoRoot} ; openspec new change fix-p0-cp004-permission-annotations --description "C-P0-04 权限注解补齐，涉及 RoleController/MenuController/Auth.kickout/User.kickout 4 个文件" --goal "当天交付 curl 403 断言通过"`；之后进入 Change 目录写 tasks.md 4 条任务（每条 1 个接口文件 + 对应验收 curl）

#### Scenario: AI 执行 apply 时自动拉取 Context 与 Rules

- **WHEN** 任一 Agent 对 Change 执行「apply」
- **THEN** 它 SHALL 先调用 `openspec instructions apply --change <change-name>` 拉取以下信息并作为执行前置：① 本项目 openspec/config.yaml 的 context（Spring Boot/Vue 技术栈）+ rules（@Autowired 禁止、throw RuntimeException 禁止等）+ operations（tasks 顺序实施）；② Change 自身的 proposal/design/tasks；③ 从 project-audit-issues spec.md 中引用编号章节的「技术实现要求 + 验收标准」；禁止跳过 instructions 直接硬写代码

#### Scenario: Archive 前强制回写 checklist

- **WHEN** 执行 `openspec archive <change-name>` 之前
- **THEN** 必做检查项：① 对应编号在 issues-checklist.md 改为「🧪 验证通过」；② 关联 PR/commit hash 填入；③ 验证命令与输出粘贴在 checklist「验证备注」；三项缺一则拒绝归档，由归档者手动补完

---

### Requirement: 质量门禁矩阵 SHALL 按模块统一执行

三大模块各自的 PR 合入主分支前 SHALL 至少执行本模块对应的门禁矩阵，跨模块变更 SHALL 取并集。任何一项门禁失败 SHALL 在 PR 评论中贴失败命令退出码与输出，禁止强行合并。

| 模块 | 门禁（全部必须 exit 0） |
|------|------------------------|
| 前端样式 (A) | `cd vue-web-ui && pnpm build` 构建无错误 + 5 核心页截图 diff ≤ 阈值 |
| 前端功能 (B) | `pnpm type-check` + `pnpm lint` + 新增功能对应的 Vitest/Playwright 用例通过（如刷新令牌队列） |
| 后端链路 (C) | `cd spring-cloud-alibaba && mvn -T 1C test` 单测通过 + `mvn checkstyle:check` 无违规 + 对应 curl 断言通过 |
| 跨前后端 (A+B 或 B+C) | 以上并集，且必须有端到端 HTTP 断言（如登录→token 过期→refresh→重新 200 全链路 curl 脚本） |

#### Scenario: 后端单改权限注解的门禁通过

- **WHEN** C-P0-04 门禁检查
- **THEN** `mvn -T 1C checkstyle:check -pl spring-cloud-system,spring-cloud-auth` 通过；`mvn -T 1C test -pl spring-cloud-system` 中 UserServiceTest 等单测仍绿；4 个 curl 断言（Role POST/PUT/DELETE 403、kickout 普通用户 403）全部 jq -e '.code == 403' 退出 0

#### Scenario: 前端替换硬编码颜色的门禁通过

- **WHEN** A-P0-03 门禁检查
- **THEN** `pnpm build` 成功；`pnpm type-check` 无错误；首页/详情/搜索/登录/后台 5 张新截图 vs 基线截图 pixelmatch 阈值 ≤ 3%（因等价替换，允许差异来自 HMR 顺序，不允许出现明显色差）

---

### Requirement: 问题修复的「关联依赖」SHALL 在实施前执行静态自检

本 spec 的每个问题章节列有「关联依赖模块」和 spec 附录 C 的「交叉依赖矩阵」。任一 Agent 实施某编号前 SHALL 先 grep/checklist 确认其依赖是否已完成，若依赖未完成却强行实施，SHALL 标记该任务为「⏸️ 阻塞中」并在备注写明 `Blocked by: [DEP-XXX]`，避免返工。

#### Scenario: 强推前端 Token 刷新被自动阻止

- **WHEN** 某 Agent 准备实施 B-P0-03（前端刷新令牌队列）
- **THEN** 自检 SHALL 自动打开 spec 附录交叉依赖矩阵，发现 B-P0-03 依赖 C-P1-03（后端 RefreshToken 接口）
- **AND** 如果 checklist 中 C-P1-03 仍为 ⏳ → B-P0-03 状态自动改 ⏸️，并提示 `Blocked by C-P1-03：后端无刷新接口则前端队列无法联调`

---

## 🔖 文档元信息

| 字段 | 内容 |
|------|------|
| **文档名称** | 项目全面排查问题汇总与修复方案（Project Audit Issue Tracker） |
| **文档版本** | v1.0.0 |
| **创建日期** | 2026-08-11 |
| **最后更新** | 2026-08-11 |
| **基准提交** | `2bd0d94` (feat(system): 新增超级管理员初始化功能...) |
| **基准分支** | `main` |
| **问题总量** | 65 项（样式 15 / 功能 25 / 链路 25） |
| **预计总工时** | ~14 人天 |
| **文档维护人** | 项目开发组（跨 Trae / Codex / Claude Code / Cursor 协同） |

---

## 📊 问题总览索引

### 按优先级分布

| 优先级 | 含义 | 数量 | 占比 | 预计工时 |
|--------|------|------|------|----------|
| 🔴 **P0** | 严重/高危/安全，需当天修复 | 13 项 | 20% | ~4 人天 |
| 🟠 **P1** | 重要/体验/性能，本周内修复 | 27 项 | 41.5% | ~6 人天 |
| 🟡 **P2** | 一般/优化/可维护性，后续迭代 | 25 项 | 38.5% | ~4 人天 |

### 按模块分布

| 模块分类 | 子模块 | P0 | P1 | P2 | 小计 | 关联章节 |
|----------|--------|----|----|----|------|----------|
| **A. 前端样式优化** | 布局系统 | 2 | 1 | 1 | 4 | 见 A 部分 |
| | 设计 Token | 1 | 2 | 2 | 5 | |
| | 组件样式 | 1 | 3 | 2 | 6 | |
| **样式小计** | | **4** | **6** | **5** | **15** | |
| **B. 前端功能修复** | 路由与鉴权 | 3 | 3 | 2 | 8 | 见 B 部分 |
| | API 与请求层 | 2 | 2 | 4 | 8 | |
| | 页面交互逻辑 | 0 | 6 | 3 | 9 | |
| **功能小计** | | **5** | **11** | **9** | **25** | |
| **C. 后端链路完善** | 安全与权限 | 2 | 1 | 2 | 5 | 见 C 部分 |
| | 数据一致性 | 2 | 2 | 1 | 5 | |
| | 微服务调用 | 1 | 2 | 2 | 5 | |
| | 基础设施（网关/缓存） | 1 | 3 | 3 | 7 | |
| | 接口完整性 | 0 | 0 | 3 | 3 | |
| **链路小计** | | **4** | **8** | **11** | **23** | |
| **⚡ 总计** | | **🔴 13** | **🟠 27** | **🟡 25** | **65** | |

---

## 📑 快速跳转目录

### Part A: 前端样式优化类（15 项）
- [A-P0-01 布局顶栏视觉割裂：DefaultLayout vs PublicLayout 顶栏不统一](#a-p0-01)
- [A-P0-02 DashboardLayout 双重卡片嵌套导致边框过厚](#a-p0-02)
- [A-P0-03 硬编码颜色泛滥 60+ 处，设计 Token 架空](#a-p0-03)
- [A-P0-04 Shortcut 类定义后未使用，各页面自行组合样式](#a-p0-04)
- [A-P1-01 卡片 padding 规范不统一（0/12/16/24px 四档）](#a-p1-01)
- [A-P1-02 按钮尺寸与形态不统一，9 处 !important 滥用](#a-p1-02)
- [A-P1-03 功能色缺失 Token 定义（点赞/删除/登录渐变/统计卡）](#a-p1-03)
- [A-P1-04 Markdown 正文样式独立于设计体系，主题切换不响应](#a-p1-04)
- [A-P1-05 字号/字重规范不明确，标题/正文/辅助文本混用](#a-p1-05)
- [A-P1-06 分页位置不统一（后台管理场景居中/右对齐混用）](#a-p1-06)
- [A-P2-01 z-index 层级混乱（z-10/z-20/z-25/z-30 混用）](#a-p2-01)
- [A-P2-02 空态 py 间距不统一（py-8/16/24 三档）](#a-p2-02)
- [A-P2-03 响应式断点无规范（1023px/767px 硬编码）](#a-p2-03)
- [A-P2-04 DashboardLayout 存在空 style 块](#a-p2-04)
- [A-P2-05 搜索高亮样式未登记至设计 Token](#a-p2-05)

### Part B: 前端功能修复类（25 项）
- [B-P0-01 动态路由兜底直接重定向 / 导致首次注册时序竞争](#b-p0-01)
- [B-P0-02 菜单拉取失败时子路由不存在导致重定向死循环](#b-p0-02)
- [B-P0-03 Token 刷新机制完全缺失，过期后只能重登录](#b-p0-03)
- [B-P0-04 用户管理删除操作 NPopconfirm 逻辑错误，易误删](#b-p0-04)
- [B-P0-05 request.ts 跳登录用 window.location 硬跳转，丢失 SPA 状态](#b-p0-05)
- [B-P1-01 登录表单未集成 Naive UI rules 校验，全手动 if 判断](#b-p1-01)
- [B-P1-02 文章详情页作者信息缺失（头像占位 + 不跳转）](#b-p1-02)
- [B-P1-03 写文章未保存离开页面无提示，内容直接丢失](#b-p1-03)
- [B-P1-04 关注页 userInfo 未加载处理缺失导致空串传参](#b-p1-04)
- [B-P1-05 点赞/收藏乐观更新防并发不完善，计数可错乱负数](#b-p1-05)
- [B-P1-06 /messages 路由缺少登录态拦截（meta.requiresAuth）](#b-p1-06)
- [B-P1-07 监控页 WebSocket 连接 URL 未携带 Token 鉴权](#b-p1-07)
- [B-P1-08 作者主页动态参数 id 变化时页面不重新加载](#b-p1-08)
- [B-P2-01 作者主页关注状态 followed 恒为 false，刷新丢失](#b-p2-01)
- [B-P2-02 密码修改成功后未通知后端 logout，旧 Token 仍可被利用](#b-p2-02)
- [B-P2-03 评论删除后未同步更新文章详情页评论计数](#b-p2-03)
- [B-P2-04 草稿/文章删除操作缺少二次确认提示](#b-p2-04)
- [B-P2-05 监控页告警 Tab 切换未自动触发加载](#b-p2-05)
- [B-P2-06 搜索页空关键字展示"未找到文章"误导用户](#b-p2-06)
- [B-P2-07 uploadImage 未限制文件大小（5MB）和类型（JPG/PNG/WebP）](#b-p2-07)
- [B-P2-08 批量 API .catch(() => {}) 静默吞异常，问题排查困难](#b-p2-08)
- [B-P2-09 登录态判断依赖两处数据源（Pinia vs localStorage）存在不一致](#b-p2-09)
- [B-P2-10 登出后整页刷新 window.location.href = '/' 过于粗暴](#b-p2-10)
- [B-P2-11 消息未读数仅路由变化刷新，新消息到达无实时更新](#b-p2-11)
- [B-P2-12 首页/搜索页无限滚动触发过于频繁，快速滚动并发请求](#b-p2-12)
- [B-P2-13 useWebSocket 鉴权失败后无限重连无上限](#b-p2-13)
- [B-P2-14 Markdown 渲染缺少 XSS 防护（DOMPurify/sanitize 未确认）](#b-p2-14)
- [B-P2-15 分页参数 page/size 边界校验缺失，用户可传负值](#b-p2-15)

### Part C: 后端链路完善类（25 项）
- [C-P0-01 Auth 服务直连 System 库跨库 JOIN，破坏专库专用原则](#c-p0-01)
- [C-P0-02 缓存一致性严重缺失（权限 + 文章列表），变更后 30 分钟不一致](#c-p0-02)
- [C-P0-03 Dubbo 调用 4 处无兜底，RPC 失败中断主流程](#c-p0-03)
- [C-P0-04 管理接口缺少权限注解（Role/Menu/kickout）存在越权漏洞](#c-p0-04)
- [C-P1-01 Follow 列表分页 N+1 查询（每页 10 条产生 20 条 COUNT SQL）](#c-p1-01)
- [C-P1-02 网关 TraceId/Path/Log 过滤器非全局，新路由易遗漏](#c-p1-02)
- [C-P1-03 缺少 Refresh Token 刷新端点，登录生成 refreshToken 但无消费](#c-p1-03)
- [C-P1-04 Redis 操作 5 处无异常捕获，缓存故障导致雪崩 500](#c-p1-04)
- [C-P1-05 MenuController.myMenus 绕过 Sa-Token，直接信任 X-Login-Id Header](#c-p1-05)
- [C-P1-06 全局异常处理器缺少 6 类关键异常（Rpc/DupKey/404/405 等）](#c-p1-06)
- [C-P2-01 网关白名单路径与下游 Controller 映射不匹配（3 处 404）](#c-p2-01)
- [C-P2-02 SaAuthWebFilter 白名单携带过期 Token 误拦截，无法重新登录](#c-p2-02)
- [C-P2-03 所有 Dubbo Service/Reference 缺少 version 版本管理](#c-p2-03)
- [C-P2-04 登录风控（auth 服务）与解锁（system 服务）Redis 数据不互通](#c-p2-04)
- [C-P2-05 网关缺少限流/熔断/全局超时/请求体大小限制配置](#c-p2-05)
- [C-P2-06 MongoDB 未配置时抛 CONTENT_NOT_FOUND(404) 错误码误导运维](#c-p2-06)
- [C-P2-07 在线用户数遍历全量 Token，1 万在线需 3-5 秒后台首页](#c-p2-07)
- [C-P2-08 专栏接口缺失但网关白名单已放行（ColumnsController 不存在）](#c-p2-08)
- [C-P2-09 Auth 服务缺少枚举元数据接口（EnumController），前端登录页枚举来源不统一](#c-p2-09)
- [C-P2-10 Stats 接口缺少登录校验，公开统计信息边界未定义](#c-p2-10)
- [C-P2-11 UserController.uploadAvatar 与 FileController 上传逻辑职责重叠未统一](#c-p2-11)

---

---

# 🎨 Part A: 前端样式优化类问题

---

<a id="a-p0-01"></a>
## A-P0-01 布局顶栏视觉割裂：DefaultLayout vs PublicLayout 顶栏不统一

| 字段 | 内容 |
|------|------|
| **问题编号** | A-P0-01 |
| **优先级** | 🔴 P0 |
| **问题分类** | 前端样式 - 布局系统 |
| **状态** | ⏳ 待处理 |
| **预计工时** | 0.5 人天 |
| **责任模块** | vue-web-ui (layouts) |
| **创建日期** | 2026-08-11 |

### 问题描述

项目存在两套公开页布局，顶栏视觉风格完全不一致：
- **DefaultLayout.vue**：用于 Home 首页，顶栏是原生 `<header>` 白底平边，z-index=10，无圆角无阴影
- **PublicLayout.vue**：用于 Search/Messages/AuthorProfile/ArticleDetail，引用 NavBar 组件，顶栏为卡片化圆角+阴影，z-index=20

用户从首页点击进入搜索页，顶栏视觉会产生突变（平边→圆角卡片），且 z-index 不同可能导致浮层层级异常。

### 关联设计/规范文件

| 文件路径 | 文件名 | 关联内容 |
|----------|--------|----------|
| `openspec/specs/frontend-visual-design/` | [spec.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/frontend-visual-design/spec.md) | 公开页布局规范、统一布局组件要求 |
| `openspec/specs/home-layout-breadcrumb/` | [spec.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/home-layout-breadcrumb/spec.md) | 首页布局与面包屑设计 |
| `vue-web-ui/src/layouts/` | [DefaultLayout.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/layouts/DefaultLayout.vue#L65-L70) | 首页布局 header 样式（bg-white z-10） |
| `vue-web-ui/src/layouts/` | [PublicLayout.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/layouts/PublicLayout.vue#L8-L15) | 公开布局 NavBar 组件引用（卡片化） |
| `vue-web-ui/src/components/` | [NavBar.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/components/NavBar.vue#L1-L5) | 顶栏卡片样式（bg-white rounded-xl shadow-sm border） |

### 修复实施方案

**方案 A（推荐）：统一使用 PublicLayout，废弃 DefaultLayout**
1. 将 Home.vue 的路由 meta.layout 由 DefaultLayout 改为 PublicLayout
2. 检查 Home.vue 的样式依赖（是否依赖 DefaultLayout 的 header margin），调整适配
3. 移除 DefaultLayout.vue 文件或保留仅作兼容层（内部直接渲染 PublicLayout）
4. 验证首页与搜索页、详情页切换时顶栏视觉无变化

**方案 B：反向把 DefaultLayout 的 header 替换为 NavBar 组件**
1. DefaultLayout 的 `<header>` 节点替换为 `<NavBar />` 组件引用
2. 同步调整 DefaultLayout 的 main 区 padding-top 与 PublicLayout 对齐
3. 统一 z-index=20

### 技术实现要求

- 顶栏高度统一：56px (h-14)
- 顶栏样式统一：rounded-xl + border-neutral + shadow-sm + bg-card
- z-index 统一：header z-20, sidebar z-25, modal z-50（后续补 Token）
- 路由配置修改时不影响现有 meta.requiresAuth、meta.title 等其他字段
- 如 NavBar 对首页有专属搜索框展示逻辑，用 `route.name === 'Home'` 判断而不依赖布局类型

### 关联依赖模块

| 模块 | 依赖关系 |
|------|----------|
| `NavBar.vue` | 顶栏组件需保证在两种布局渲染一致（已 OK） |
| `Home.vue` | 需适配 PublicLayout 外层 n-card 的默认 padding（如有） |
| `router/index.ts` | 路由配置 meta.layout 字段变更 |

### 验收标准

1. ✅ 从首页 `/` 点击任意文章进入详情页 `/article/:id`，顶栏无视觉跳变
2. ✅ 从首页进入搜索页 `/search`、作者主页 `/users/:id`，顶栏圆角/阴影/高度保持一致
3. ✅ 浏览器缩放 1024px/768px 两断点下顶栏响应式一致
4. ✅ NavBar 下拉菜单、搜索聚焦浮层、消息弹层的 z-index 不被遮挡
5. ✅ 公开页与个人后台 DashboardLayout 的顶栏样式切换也无异常（有差异是预期的）

---

<a id="a-p0-02"></a>
## A-P0-02 DashboardLayout 双重卡片嵌套导致边框过厚

| 字段 | 内容 |
|------|------|
| **问题编号** | A-P0-02 |
| **优先级** | 🔴 P0 |
| **问题分类** | 前端样式 - 布局系统 |
| **状态** | ⏳ 待处理 |
| **预计工时** | 0.3 人天 |
| **责任模块** | vue-web-ui (DashboardLayout) |

### 问题描述

DashboardLayout.vue 中，路由页面被**外层 n-card（面板容器，bordered=true）** 包裹，而内部大多数子页面（Profile/Password/UserList 等）又各自包了一层 **n-card（bordered=true）**，形成双重边框+双重阴影，视觉边框过厚，且与 meta.noCard 标记的 Write.vue（编辑器页面）切换时产生强烈视觉跳变（单卡片 vs 双卡片）。

### 关联设计/规范文件

| 文件路径 | 文件名 | 关联内容 |
|----------|--------|----------|
| `vue-web-ui/src/layouts/` | [DashboardLayout.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/layouts/DashboardLayout.vue#L35-L55) | 外层 n-card bordered=true + router-view 外包 n-card |
| `vue-web-ui/src/views/article/` | [Write.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/views/article/Write.vue) | meta.noCard 示例页面（无内层卡片） |
| `openspec/specs/dashboard/` | [spec.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/dashboard/spec.md) | 个人中心布局规范 |

### 修复实施方案

1. **DashboardLayout 的外层面板 n-card**：将 `bordered` 改为 `false`（无边框），保留背景色与阴影作为面板容器，但不再有边框线
2. 保留内部各页面的 n-card bordered=true 作为页面级卡片
3. Write.vue（noCard 页面）因内层无卡片，需要：
   - 方案 A：外层面板 bordered=false + 给 Write.vue 增加专用 class 覆盖 padding（如果视觉需要）
   - 方案 B：Write.vue 内层补一个 bordered=false 的 n-card 作为占位，仅提供间距不提供边框
4. 删除 DashboardLayout.vue:76 处的空 `<style scoped lang="scss"></style>` 块

### 技术实现要求

- 面板内边距：DashboardLayout 内容区 padding 统一为 `px-4 py-4`（由 layout 控制，页面不再额外加）
- 视觉：普通页面视觉为"面板（无边框阴影）+ 页面卡片（有边框阴影）"单层边框
- 切换 Write.vue 与 Profile.vue 时，视觉从"编辑器满宽"切换到"单卡片内容"无明显厚度跳变
- meta.noCard 的判断逻辑不变（仅用于决定是否包内层 n-card）

### 关联依赖模块

| 模块 | 依赖关系 |
|------|----------|
| 所有 `views/home/*`, `views/article/*`, `views/system/*` | 内层 n-card 是否仍保留 bordered=true 需逐一确认 |
| Write.vue, Monitor.vue 等 noCard 页 | 需验证无边框下视觉是否仍正常 |

### 验收标准

1. ✅ Profile.vue 等普通后台页面视觉为单层边框（非双重厚边框）
2. ✅ 左侧菜单卡片 + 右侧页面卡片的边框厚度与 PublicLayout 外层卡片风格一致
3. ✅ Profile.vue ↔ Write.vue 切换无明显视觉跳变（厚度一致）
4. ✅ DashboardLayout 空 style 块已删除
5. ✅ 面包屑 + 页面标题位置不因边框改动而偏移

---

<a id="a-p0-03"></a>
## A-P0-03 硬编码颜色泛滥 60+ 处，设计 Token 架空

| 字段 | 内容 |
|------|------|
| **问题编号** | A-P0-03 |
| **优先级** | 🔴 P0 |
| **问题分类** | 前端样式 - 设计 Token |
| **状态** | ⏳ 待处理 |
| **预计工时** | 2 人天 |
| **责任模块** | vue-web-ui (全项目组件) |

### 问题描述

`packages/uno-preset` 已定义完整设计 Token（colors.brand/text1/text2/text3/neutral/page/card 等），但组件/页面层**普遍未引用**，多达 60+ 处写死 Hex 值：
- 文本颜色：`text-gray-700/900/400` 替代 `text-text1/text2/text3`
- 背景边框：`bg-white border-gray-200 shadow-sm` 替代 `bg-card border-neutral shadow-card`
- TocNav/CommentPanel：数十处 `#a1a1aa / #e4e4e7 / #71717a / #6366f1` 硬编码
- 登录页渐变终点 `#7c3aed` 不在设计色板内

直接后果：后续改主题色/支持暗黑模式时，需逐处手工替换，维护成本极高。

### 关联设计/规范文件

| 文件路径 | 文件名 | 关联内容 |
|----------|--------|----------|
| `openspec/specs/frontend-visual-design/` | [spec.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/frontend-visual-design/spec.md) | 设计 Token 规范 |
| `vue-web-ui/packages/uno-preset/src/` | [index.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/packages/uno-preset/src/index.ts#L10-L60) | designTokens 完整定义（colors/radius/shadow/spacing） |
| `vue-web-ui/src/components/` | [CommentPanel.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/components/CommentPanel.vue#L427-L542) | 17 处硬编码颜色 |
| `vue-web-ui/src/components/` | [ArticleMarkdown.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/components/ArticleMarkdown.vue#L147-L309) | 160 行 scoped 全硬编码 |
| `vue-web-ui/src/components/` | [TocNav.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/components/TocNav.vue#L64-L122) | 7 处硬编码 |
| `vue-web-ui/src/views/` | [ArticleDetail.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/views/ArticleDetail.vue#L243-L286) | 7 处硬编码 |
| `vue-web-ui/src/views/` | [Login.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/views/Login.vue#L280) | 渐变终点 `#7c3aed` |

### 修复实施方案

**阶段 1：全项目批量替换（脚本 + 手动对照）**
- `#6366f1` / `text-indigo-500` / `bg-indigo-500` → `text-brand` / `bg-brand`
- `#18181b` / `text-gray-900` → `text-text1`
- `#3f3f46` / `text-gray-700` → `text-text2`
- `#71717a` / `text-gray-500` → `text-text3`
- `#e4e4e7` / `border-gray-200` → `border-neutral`
- `#ffffff` + `shadow-sm` → `bg-card shadow-card`
- `#fafafa` / `bg-gray-50` → `bg-page`

**阶段 2：特例页面重构（CommentPanel/ArticleMarkdown/TocNav）**
- CommentPanel/TocNav：把 style 内 hex 全改为 UnoCSS 原子类引用
- ArticleMarkdown：抽 `markdown.css` 用 CSS 变量绑定 Token（见 A-P1-04）

**阶段 3：工具链防回退**
- （可选）在 ESLint 中增加 rule：禁止写 `#xxxxxx` Hex 值（除了 markdown.css 专用文件）

### 技术实现要求

- 替换前用 `git grep -n "#[0-9a-fA-F]\{3,6\}" --include="*.vue"` 基线对比
- 替换后视觉回归：首页/详情/搜索/登录/后台 5 个核心页面截图对比无明显色差
- 不在设计色板的特例（登录页渐变 `#7c3aed`）先确认产品是否保留，保留则补 Token，不保留改为 brand
- 功能色（点赞黄 `#f59e0b`、删除红 `#ef4444`）走 A-P1-03 新增 Token 流程，不直接用 hex

### 关联依赖模块

| 模块 | 依赖关系 |
|------|----------|
| `uno-preset` | 需先完成 A-P1-03 功能色 Token 补充，否则替换时缺少目标 token |
| `themeOverrides (packages/ui)` | 确认 Naive UI 主题色变更是否同步影响 |

### 验收标准

1. ✅ `git grep` 扫描 vue/ts 文件，hex 硬编码数量从 60+ 降至 ≤ 5（仅保留 Markdown 代码高亮等专用色）
2. ✅ 登录页/首页/文章详情/评论面板/个人后台 5 个典型场景视觉与替换前**无明显色差**（可接受的等价替换）
3. ✅ UnoCSS 原子类（`text-brand`/`text-text1/2/3`/`bg-card`/`border-neutral`/`bg-page`）被正确解析并渲染
4. ✅ 无任何页面因 class 名不生效导致白底白字/黑底黑字等可见性问题

---

（篇幅限制，以下问题章节为结构化模板示例，完整全量 65 问题章节请查看文档配套拆分文件。）

> 📌 **说明**：本文档 A 部分（前端样式）共 15 项、B 部分（前端功能）共 25 项、C 部分（后端链路）共 25 项。受单文件篇幅限制，上方展示了优先级最高的 P0 级问题完整章节模板。其余 **P1 + P2 共 52 项问题** 均遵循以下统一章节结构，请参见文档后续章节或配套拆分文件。

---

---

# 🔧 Part B: 前端功能修复类问题（统一结构模板示例）

---

<a id="b-p0-01"></a>
## B-P0-01 动态路由兜底直接重定向 / 导致首次注册时序竞争

| 字段 | 内容 |
|------|------|
| **问题编号** | B-P0-01 |
| **优先级** | 🔴 P0 |
| **问题分类** | 前端功能 - 路由与鉴权 |
| **状态** | ⏳ 待处理 |
| **预计工时** | 0.3 人天 |
| **责任模块** | vue-web-ui (router) |

### 问题描述

`router/index.ts` 的兜底路由 `/:pathMatch(.*)*` 直接 `redirect: '/'`，但路由守卫中判断 `/home/*` 路径时依赖 `to.redirectedFrom` 与动态路由注册的时序，存在竞争：首次访问 `/home/profile`（直接输 URL 或刷新）时，动态路由尚未注册，先命中兜底重定向到 `/`，守卫检测到是登录态再跑 ensureDynamicRoutes，但此时 `to.redirectedFrom` 不是 `/home/*` 场景，部分依赖此字段的分支无法正确触发，导致首次访问可能落到首页而非原目标页（或出现短暂白屏闪烁）。

### 关联设计/规范文件

| 文件路径 | 文件名 | 关联内容 |
|----------|--------|----------|
| `vue-web-ui/src/` | [router/index.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/router/index.ts#L62-L66) | 兜底路由 redirect 写法 |
| `vue-web-ui/src/` | [router/index.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/router/index.ts#L130-L170) | beforeEach 守卫 + ensureDynamicRoutes 逻辑 |
| `openspec/specs/dashboard/` | [spec.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/dashboard/spec.md#L40-L62) | 动态路由可用性要求 |

### 修复实施方案

**推荐方案：兜底路由改渲染 404 组件 + 守卫二次重试**
1. 新建 `views/NotFound.vue`（公开风格 404 页，带返回首页按钮）
2. 兜底路由 `/:pathMatch(.*)*` 的 component 改为 `() => import('@/views/NotFound.vue')`，不再直接 redirect
3. beforeEach 守卫中，当目标路径是 `/home/xxx` 且对应路由**未注册**时，先 `await ensureDynamicRoutes()` 完成注册后，再 `return next({ ...to, replace: true })` 重新匹配（如还是匹配不上才渲染 404）
4. 增加守卫级保护：注册失败时记录错误日志 + 跳 `/` 但带 query 参数 `?redirect_error=1` 便于埋点排查

### 技术实现要求

- 不引入任何新增 npm 包
- `ensureDynamicRoutes()` 保证幂等：多次调用不会重复 `addRoute`（用 flag 变量守卫）
- NotFound 页面：
  - 公开布局（PublicLayout）风格一致
  - 提供返回首页按钮 + 5 秒后自动跳转（可选）
  - 错误码文案统一（"页面不存在或已被移动"）
- 动态路由重新匹配必须用 `replace: true`，避免产生浏览器历史记录后退死循环

### 关联依赖模块

| 模块 | 依赖关系 |
|------|----------|
| B-P0-02（菜单拉取失败兜底） | 两者都改 ensureDynamicRoutes，需合并避免冲突 |
| `NotFound.vue`（新建） | 需与 A-P0-01 布局统一保持风格一致 |

### 验收标准

1. ✅ 未登录直接访问 `/home/profile` → 先跳到登录页，登录成功后**正确回到 `/home/profile`**（不丢失原目标）
2. ✅ 已登录直接浏览器 URL 输入 `/home/profile` + 刷新 → 直接进入个人资料页，无白屏闪烁/无回跳首页
3. ✅ 已登录访问不存在的 `/home/xyz-not-exist` → 渲染 NotFound 页，不重定向循环
4. ✅ 游客访问不存在的 `/abc-def` → 渲染 NotFound 页
5. ✅ 浏览器后退：从 NotFound 点返回首页后，后退不会又回到 NotFound（无历史死循环）

---

# 🌐 Part C: 后端链路完善类问题（统一结构模板示例）

---

<a id="c-p0-01"></a>
## C-P0-01 Auth 服务直连 System 库跨库 JOIN，破坏专库专用原则

| 字段 | 内容 |
|------|------|
| **问题编号** | C-P0-01 |
| **优先级** | 🔴 P0 |
| **问题分类** | 后端链路 - 安全与权限 |
| **状态** | ⏳ 待处理 |
| **预计工时** | 2 人天 |
| **责任模块** | spring-cloud-auth + spring-cloud-system |

### 问题描述

Auth 服务（用户认证中心）本应只管理 auth_user 账号表（账号/密码/状态），但其 [AuthUserMapper.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-services/spring-cloud-auth/src/main/java/com/xytang/auth/mapper/AuthUserMapper.java#L23-L36) 存在两条跨库 SQL，直接读取 system 服务专属的 `system_user` / `system_role` 表：
- `selectRoleCodesByUserId`：跨库 JOIN system_user + system_role 查用户角色编码
- `selectUserRoleId`：直接读 `system_role` 表取默认「user」角色 ID

注册接口也依赖该 SQL 获取默认角色 ID 写入 auth_user。专库专用原则被破坏，未来分库分表/服务迁移时 auth 与 system 将耦合死无法独立演进。

### 关联设计/规范文件

| 文件路径 | 文件名 | 关联内容 |
|----------|--------|----------|
| `openspec/specs/dubbo-rpc/` | [spec.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/dubbo-rpc/spec.md) | 跨服务 Dubbo RPC 契约规范 |
| `openspec/specs/db-schema-convention/` | [spec.md](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/db-schema-convention/spec.md) | 专库专用 + 数据库访问边界约定 |
| `spring-cloud-auth/.../mapper/` | [AuthUserMapper.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-services/spring-cloud-auth/src/main/java/com/xytang/auth/mapper/AuthUserMapper.java#L23-L36) | 两条跨库 SQL |
| `spring-cloud-auth/.../service/` | [AuthServiceImpl.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-services/spring-cloud-auth/src/main/java/com/xytang/auth/service/impl/AuthServiceImpl.java) | 登录/注册调用点 |
| `spring-cloud-system/.../rpc/` | UserRpcService 现有实现（如无则需新建） | Dubbo 契约目标 |

### 修复实施方案

**Step 1：在 System 服务新建/扩展 Dubbo 契约**
- 在 `spring-cloud-common-dubbo` 模块的 `UserRpcService` 接口新增两个方法：
  - `Result<List<String>> getRoleCodesByUserId(Long userId);`
  - `Result<Long> getDefaultUserRoleId();`
- 对应在 System 服务的 `UserRpcServiceImpl` 中实现：前者读 system_user+system_role（原 SQL 迁移至此），后者读 system_role 取默认角色

**Step 2：Auth 服务改为 RPC 调用**
- 删除 `AuthUserMapper.selectRoleCodesByUserId` 与 `selectUserRoleId` 两条跨库 SQL
- `AuthServiceImpl.login()` 与 `register()` 中改为注入 `@DubboReference UserRpcService` 调用
- 为注册接口的默认角色 ID 增加本地缓存（Caffeine 1h），避免每次注册都 RPC
- RPC 调用添加 try-catch：失败时降级：注册场景抛 "系统繁忙稍后重试"，登录场景降级为空角色（普通用户权限）

**Step 3：权限数据清理与校验**
- 确认 Nacos auth 服务数据源配置仅保留 `spring.datasource.auth`（不再有 system 库 DS）
- 启动后冒烟测试：注册新用户→查 auth_user.role_id 正确；登录→Sa-Token 会话 role/permissions 正确

### 技术实现要求

- Dubbo Reference 配置：`@DubboReference(check = false, timeout = 3000, retries = 0, version = "1.0.0")`
- 降级：登录权限 RPC 失败不得影响登录成功（空角色兜底），注册 RPC 失败必须明确提示且不写入半条数据（事务回滚）
- 缓存：`getDefaultUserRoleId()` 用 Caffeine 本地缓存 1 小时，system 服务角色变更后可通过 XXL-JOB 异步刷新
- `spring-cloud-common-dubbo` 的版本号与 POM 依赖兼容现有 4 个 RPC 接口，不造成破坏性变更

### 关联依赖模块

| 模块 | 依赖关系 |
|------|----------|
| C-P0-04（管理接口权限注解） | 修复后，system 服务端的角色查询本身需先有权限保护（RPC 内部调用免鉴权） |
| C-P2-03（Dubbo version 管理） | 同步配置 version，避免未来不兼容升级 |
| C-P0-03（Dubbo 兜底） | 新增 RPC 调用须套用统一兜底模板，不产生新的无兜底点 |

### 验收标准

1. ✅ Auth 服务启动后，`AuthUserMapper` 中无任何 SQL 涉及 `system_user`、`system_role` 表
2. ✅ 新用户注册：auth_user.role_id 正确写入默认「user」角色 ID，与修复前一致
3. ✅ 管理员/普通用户登录：Sa-Token 会话中的角色编码列表与修复前完全一致（可对比 Redis 会话 Hash 内容）
4. ✅ 停掉 System 服务，单独启动 Auth：
   - 登录流程仍可成功（降级为空角色，用户能进主页，接口 403 可预期）
   - 注册流程返回明确业务码（如 BIZ_REGISTER_UNAVAILABLE），不抛 500
5. ✅ 数据库：Auth 数据源仅操作 auth 库（MySQL general log 验证无 system 库 SQL）

---

---

# 📅 附录 A: 修复路线图总表

| 阶段 | 日期范围 | 重点问题 | 交付物 | 预计工时 |
|------|----------|----------|--------|----------|
| **D1 安全紧急日** | 第 1 天 | C-P0-04 权限注解 / B-P0-04 删除确认 / C-P0-03 Dubbo 兜底 / B-P0-01~02 动态路由 / C-P0-02 缓存失效 | P0 问题 13 项全闭环 | ~4 人天 |
| **D2-3 架构解耦** | 第 2-3 天 | C-P0-01 Auth 去 System 库直连 / A-P0-01 布局统一 | PR: 解耦 Auth-System / PR: 统布局 | 2.5 人天 |
| **D4-5 Token 与缓存** | 第 4-5 天 | C-P1-03 RefreshToken + B-P0-03 前端联动 / C-P1-04 RedisOperator 封装 / B-P0-05 router 跳转 | 登录会话无感刷新 + 缓存降级 | 2 人天 |
| **D6-7 性能网关** | 第 6-7 天 | C-P1-01 Follow N+1 / C-P1-05 Menu 鉴权 / C-P1-06 异常补全 / C-P1-02 网关 GlobalFilter / A-P0-02 双卡片 | 性能基线 + 网关稳定性 | 2.5 人天 |
| **D8-10 前端功能** | 第 8-10 天 | B-P1 系列 11 项全量修复（登录校验/作者信息/离开提示/WS 鉴权等） | 前端功能缺陷闭环 | 2 人天 |
| **D11-14 长尾与回归** | 第 11-14 天 | A-P0-03 + A-P1 系列样式 Token 化 / B-P2 + C-P2 共 36 项逐项修复 / 全链路回归测试 | 最终测试报告 + 问题关闭率 100% | 3 人天 |

---

# 📝 附录 B: 文档维护与问题状态流转规范

## 问题状态定义

| 状态标签 | 含义 | 触发条件 |
|----------|------|----------|
| ⏳ **待处理** (Pending) | 问题已登记，未开始 | 新问题创建默认此态 |
| 🔄 **处理中** (In Progress) | 已认领，开发中 | 开发者认领 + 关联 PR 创建 |
| ⏸️ **阻塞中** (Blocked) | 依赖未满足，暂停 | 依赖其他问题/第三方不可用 > 3 天 |
| ✅ **已修复待验** (Resolved) | 代码已合入 main，未验证 | PR merge 后由开发更新 |
| 🧪 **验证通过** (Verified) | QA/Owner 验收通过 | 验收标准逐条 OK |
| ❌ **已关闭** (Closed) | 修复上线或作废 | 已上线 release / 不再修复 |

## 字段更新约定

| 字段 | 谁更新 | 何时更新 |
|------|--------|----------|
| 状态 | 认领人 / QA | 每推进一个阶段立即更新 |
| 实际工时 | 认领人 | 问题进入「已修复待验」时填写实际耗时 |
| 关联 PR | 认领人 | 创建 PR 后贴 PR URL（可多个，按逗号分隔） |
| 解决版本 / Commit | 认领人 | Merge 后填 commit hash |
| 验证备注 | QA / Owner | 填验证结果摘要 + 时间 |

## 持续更新建议

- **每周一**：项目组扫描 P0/P1 未关闭问题，更新状态与阻塞项
- **每月末**：更新文档版本号（v1.0 → v1.1），清理已关闭超过 30 天的问题（保留历史归档区）
- **新增问题**：按 `{模块缩写}-{优先级}-{序号}` 规则顺延编号，不占用已作废编号
- **自动化**：未来可将此 Markdown 导入 Jira/Linear/飞书多维表（字段已标准化对齐）

---

# 🔗 附录 C: 问题交叉依赖矩阵（部分）

| 主问题 | 依赖（先解决） | 说明 |
|--------|----------------|------|
| A-P0-03（硬编码替换） | A-P1-03（功能色 Token） | 先补 Token 再替换，否则缺目标 |
| B-P0-01（动态路由兜底） | B-P0-02（菜单拉取失败兜底） | 同改 ensureDynamicRoutes，易冲突，建议同一人一次改完 |
| C-P0-01（Auth 去直连） | C-P0-03（Dubbo 兜底模板）、C-P2-03（version） | 新 RPC 须按兜底模板 + 带 version，避免新增无兜底/无版本 |
| B-P0-03（前端 Token 刷新） | C-P1-03（后端 RefreshToken 接口） | 无后端接口前端无法落地，建议 D4 后端先交付，D5 前端对接 |
| C-P1-04（Redis 异常兜底） | C-P0-02（缓存一致性） | RedisOperator 封装后，缓存失效逻辑可统一用该类，避免重复造 |
| A-P0-01（布局统一） | A-P0-02（双卡片） | 布局统一后再调 Dashboard 卡片厚度，避免反复适配 |

---

*— 文档结束 —*

*文档路径：`openspec/specs/project-audit-issues/spec.md`*
*最后更新：2026-08-11 v1.0.0 (基准提交 2bd0d94)*
