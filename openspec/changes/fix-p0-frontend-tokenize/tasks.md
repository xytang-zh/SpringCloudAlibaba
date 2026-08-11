# Tasks

## 0. 前置（change 就绪）

- [x] 0.1 创建 openspec/changes/fix-p0-frontend-tokenize 四件套（.openspec.yaml / proposal.md / design.md / tasks.md）
- [x] 0.2 更新 issues-checklist.md A-P1-03 L19 / A-P0-03 L15：状态 ⏳→🔄 处理中，认领人 Trae（**注意：最终回写在 commit 2**）

---

## Step 1: A-P1-03 补功能色语义 Token（先做，保证后续替换有目标 class）

- [ ] 1.1 扩展 `@sca/uno-preset/src/index.ts` 的 `designTokens.colors`：
  - [ ] 新增 `like: '#f59e0b'`（点赞 amber-500）
  - [ ] 新增 `danger-deep: '#ef4444'`（删除深红 red-500）
  - [ ] 新增 `login-gradient-start: '#6366f1'`（登录渐变起点，复用 brand）
  - [ ] 新增 `login-gradient-end: '#7c3aed'`（登录渐变终点 violet-600）
  - [ ] 新增 `stat-card-bg: '#f0fdfa'`（统计卡背景 teal-50）
  - [ ] 确认 `neutral.border` / `neutral['border-light']` 已存在（designTokens 已定义）
- [ ] 1.2 新增 `preflight` 段注入 CSS var 到 :root：
  - [ ] 生成 `--color-like` / `--color-danger-deep` / `--color-login-gradient-start` / `--color-login-gradient-end` / `--color-stat-card-bg`
  - [ ] 同步生成 `--color-text1/2/3` / `--color-brand` / `--color-error` 等既有 token 的 CSS var（保证 scoped style 可用全量）
  - [ ] 生成 `--color-neutral-border` / `--color-neutral-border-light` / `--color-page` / `--color-card`
- [ ] 1.3 TypeScript 类型 + 导出验证：
  - [ ] 确认 `designTokens` 仍是 `as const`，类型推断正确
  - [ ] `unoPreset()` function 合并 preflight
  - [ ] `pnpm type-check` 通过（在 vue-web-ui 目录）
- [ ] 1.4 最小验证：临时加一页用 `text-like bg-danger-deep`，uno.config 构建后确认 CSS 产出（或 unocss inspect）→ 通过后还原

验收：
- ✅ UnoCSS 可解析 text-like / bg-like / text-danger-deep / bg-danger-deep / text-login-gradient-end / bg-stat-card-bg
- ✅ `:root` 上有对应 --color-xxx CSS 变量
- ✅ `pnpm type-check` 无 error

---

## Step 2: A-P0-03 硬编码基线清单生成（替换前存档）

- [ ] 2.1 执行：`cd vue-web-ui ; git grep -nE '#[0-9a-fA-F]{6}|rgba\(' src --include=*.vue --include=*.ts | Out-File -Encoding utf8 hardcode-baseline.txt`
- [ ] 2.2 统计数量（≥60 为预期），按色值分组（用脚本或手动），与 design.md 色值映射表对照

验收：
- ✅ 有基线清单存档，替换后可 diff 对比

---

## Step 3: A-P0-03 批量替换（按映射表逐文件）

### 3.1 核心组件（高优先级，硬编码密集）

- [ ] 3.1.1 `src/components/CommentPanel.vue`：17 处替换（style scoped hex → CSS var；模板内 class 写死 → 原子类）
- [ ] 3.1.2 `src/components/ArticleMarkdown.vue`：160 行 scoped 替换 hex → CSS var（不重构 mdBody 结构）
- [ ] 3.1.3 `src/components/TocNav.vue`：7 处替换
- [ ] 3.1.4 `src/views/Login.vue`：渐变终点 `#7c3aed` → var(--color-login-gradient-end)；其余文本/边框 hex 替换
- [ ] 3.1.5 `src/views/ArticleDetail.vue`：7 处替换

### 3.2 其余 views/components（按 grep 清单逐一）

- [ ] 3.2.1 `text-gray-900` → `text-text1`（#18181b）
- [ ] 3.2.2 `text-gray-700` → `text-text2`（#3f3f46）
- [ ] 3.2.3 `text-gray-500` / `text-gray-400` → `text-text3`（#71717a / #a1a1aa 近似）
- [ ] 3.2.4 `border-gray-200` → `border-neutral`（#e4e4e7）
- [ ] 3.2.5 `border-gray-100` → `border-neutral-light`（#f4f4f5）
- [ ] 3.2.6 `bg-gray-50` → `bg-page`（#fafafa）
- [ ] 3.2.7 `bg-white shadow-sm` → `bg-card shadow-card`
- [ ] 3.2.8 `text-indigo-500` / `bg-indigo-500` → `text-brand` / `bg-brand`
- [ ] 3.2.9 `text-amber-500` / bg-amber → `text-like` / `bg-like`（点赞色）
- [ ] 3.2.10 `text-red-500` / 删除操作 → `text-danger-deep`（删除深红）
- [ ] 3.2.11 统计卡（Stats.vue）背景 `#f0fdfa` → `bg-stat-card-bg`
- [ ] 3.2.12 `shadow-sm` / 自定义阴影 rgba → `shadow-card / shadow-hover / shadow-pop`（如适用）

### 3.3 例外保留（允许 ≤5 处）

- [ ] 3.3.1 ArticleMarkdown.vue 内 markdown 代码高亮专用 `#fde68a` / 语法色：保留不动（属 A-P2-05）
- [ ] 3.3.2 若有 SVG fill 内嵌 hex（非功能色）：评估后保留或替换

验收：
- ✅ `git grep -nE '#[0-9a-fA-F]{6}|rgba\(' src --include=*.vue --include=*.ts` 结果从 60+ → ≤8（含 5 处 markdown 例外 + 3 处 SVG 可接受）
- ✅ 无 "白底白字"（text-text1 on bg-card 反色 class）、无未解析 class（text-brand 实际生效）

---

## Step 4: 前端质量门禁（spec L140-142）

- [ ] 4.1 检查 node_modules：不存在则 `cd vue-web-ui ; npm.cmd i -g pnpm ; pnpm install --frozen-lockfile`
- [ ] 4.2 `cd vue-web-ui ; pnpm build` → 构建成功（exit 0）
- [ ] 4.3 `cd vue-web-ui ; pnpm type-check` → 0 error（vue-tsc exit 0）
- [ ] 4.4 人工走查 5 核心页（首页 / 详情 / 搜索 / 登录 / 后台）：无可见性 bug、颜色视觉一致

验收：
- ✅ build + type-check 双 0
- ✅ 无可读性 bug

---

## Step 5: Git 双提交 + issues-checklist 回写

- [ ] 5.1 **Commit 1（主代码）**：
  - [ ] 首行：`feat(frontend): [A-P1-03+A-P0-03] 补功能色语义 Token + 60+ 硬编码批量等价替换`
  - [ ] Body：`See openspec/specs/project-audit-issues/spec.md#a-p1-03` + `#a-p0-03`
  - [ ] 包含：uno-preset/index.ts + 所有 vue/ts 替换文件 + hardcode-baseline.txt（可选项）
- [ ] 5.2 **Commit 2（issues-checklist 回写）**：
  - [ ] 修改 `openspec/specs/project-audit-issues/issues-checklist.md`：
    - [ ] A-P1-03（L19）：状态 → ✅ 已修复待验；实际工时 → 0.3d；认领人 → Trae；关联 Commit → Commit1 hash；解决版本 → fix-p0-frontend-tokenize
    - [ ] A-P0-03（L15）：状态 → ✅ 已修复待验；实际工时 → 2d；认领人 → Trae；关联 Commit → Commit1 hash；解决版本 → fix-p0-frontend-tokenize
  - [ ] 首行：`chore(meta): [A-P1-03+A-P0-03] 回写 issues-checklist 状态与工时`
- [ ] 5.3 统计最终替换清单：N 处替换 / M 处保留例外

---

## 最终验收（完成所有 ✅）

- [ ] A-P1-03 Token 补全 + A-P0-03 60+ 替换全完成
- [ ] pnpm build 0 error
- [ ] pnpm type-check 0 error
- [ ] Git 双提交 hash 生成
- [ ] checklist 两行 ✅ + 工时/commit/Change 名填完
