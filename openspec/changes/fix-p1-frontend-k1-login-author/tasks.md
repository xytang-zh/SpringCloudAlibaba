# Tasks: Fix P1 Frontend K1 Login + Author (B-P1-01 + B-P1-02)

**任务 1：OpenSpec Change 骨架（四件套）**
- [x] 1.1 创建 `openspec/changes/fix-p1-frontend-k1-login-author/` 目录
- [x] 1.2 创建 `.openspec.yaml`（skip_specs=true + specs=project-audit-issues + goal 描述 B-P1-01+02）
- [x] 1.3 创建 `proposal.md`（B-P1-01/02 Why/What/Capabilities/Impact/Non-Goals 五章）
- [x] 1.4 创建 `design.md`（Context + Goals/Non-Goals + D1~D5 + 三章验收脚本）
- [x] 1.5 创建 `tasks.md`（本文件）

**任务 2：issues-checklist.md 状态流转 ⏳ → 🔄**
- [x] 2.1 B-P1-01 行：`⏳ 待处理` → `🔄 处理中`，认领人 `Trae`，解决版本 `fix-p1-frontend-k1-login-author`
- [x] 2.2 B-P1-02 行：`⏳ 待处理` → `🔄 处理中`，认领人 `Trae`，解决版本 `fix-p1-frontend-k1-login-author`

**任务 3：代码探查（grep 静态定位）**
- [ ] 3.1 Login.vue：定位 formItem 手动 if/else 段、showMessageToast 调用、username/password/captcha/rememberMe 校验点
- [ ] 3.2 ArticleDetail.vue：定位作者信息渲染区（article.author 字符串）、确认是否已用 n-avatar/router-link/bio
- [ ] 3.3 AuthorHome.vue：探查作者区 avatar/bio 展示方式，对齐 ArticleDetail 风格参考
- [ ] 3.4 探查 socialRpcService.getUserBrief 位置（`src/api` 或 `@sca/rpc`）及入参/出参类型

**任务 4：B-P1-01 修复 - Login.vue 集成 Naive UI rules**
- [ ] 4.1 `<n-form>` 加 `:model="form" :rules="rules" ref="formRef"`，`<n-form-item>` 分别加 `path="username" / "password" / "captcha"`
- [ ] 4.2 新增 `const formRef = ref<FormInst | null>(null)`，引入类型 `import type { FormInst, FormRules } from 'naive-ui'`
- [ ] 4.3 新增 `rules` 对象（reactive<FormRules>），对齐 6 条手动校验：
  - [ ] username：`required: true, message: '请输入用户名', trigger: 'blur'` + `min: 3, max: 20, message: '用户名长度3-20位', trigger: 'blur'` + `pattern: /^[a-zA-Z0-9_]+$/, message: '用户名仅允许字母数字下划线', trigger: 'blur'`
  - [ ] password：`required: true, message: '请输入密码', trigger: 'blur'` + `min: 8, max: 32, message: '密码长度8-32位', trigger: 'blur'` + `pattern: /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[@$!%*?&])[A-Za-z\d@$!%*?&]{8,}$/, message: '密码需包含大小写字母、数字和特殊字符', trigger: 'blur'`
  - [ ] captcha：`required: true, message: '请输入验证码', trigger: 'blur'` + `len: 4, pattern: /^[a-zA-Z0-9]{4}$/, message: '验证码为4位字母数字', trigger: 'blur'`
- [ ] 4.4 整段删除手动 if/else 校验（含 showMessageToast 调用、空串判断、length 判断、regex 判断）
- [ ] 4.5 提交按钮处理函数：改为 `formRef.value?.validate().then(() => submitForm()).catch((err) => { console.warn('表单校验失败:', err); message.error('请检查输入') })`
- [ ] 4.6 红线检查：TS strict 0 any、无裸 catch、无新增 npm 包

**任务 5：B-P1-02 修复 - ArticleDetail.vue 作者卡片补齐**
- [ ] 5.1 从 article 对象提取 authorId：优先 `article.authorId`，次选 `article.author?.id`
- [ ] 5.2 定义 `interface AuthorBrief { id: number|string; nickname: string; avatar?: string; bio?: string }`，`const authorBrief = ref<AuthorBrief>({ id: '', nickname: '', avatar: '', bio: '' })`
- [ ] 5.3 onMounted / watch article 变化：
  - 优先填充：`article.author?.nickname ? { id, nickname, avatar, bio } 直接赋值给 authorBrief.value`
  - 缺字段时调 `socialRpcService.getUserBrief(authorId)`，`.then(res => authorBrief.value = { id: res.data.id, nickname: res.data.nickname, avatar: res.data.avatar, bio: res.data.bio })`
  - `.catch((err) => { console.warn('getUserBrief 失败:', err) })` 至少 console.warn
- [ ] 5.4 模板作者区重构：
  - [ ] 外框 `<router-link :to="`/author/${authorBrief.value.id}`" class="flex items-center gap-3 no-underline text-text1 hover:text-brand transition-colors">` 包裹 avatar + 名字 + bio 容器
  - [ ] `<n-avatar :src="authorBrief.value.avatar || undefined" round size="large">` + `<template #fallback>` 插槽显示首字母（`authorBrief.value.nickname?.charAt(0)?.toUpperCase() || 'U'`）
  - [ ] 右侧 `<div class="flex flex-col">`：上一行作者名 `text-base font-medium`，下一行 bio `text-sm text-text3 line-clamp-2`（无 bio 显示"暂无简介"占位）
- [ ] 5.5 红线检查：TS strict 0 any、无裸 catch、无新增 npm 包

**任务 6：AuthorHome.vue 对齐（K1 同视图族）**
- [ ] 6.1 检查 AuthorHome 作者头像区：若 avatar 为 null/空串是否有 fallback（无则补 n-avatar #fallback 首字母）
- [ ] 6.2 检查风格间距：avatar size / 文字大小 / 颜色 与 ArticleDetail 作者区大致一致（避免跳转后视觉跳变）

**任务 7：静态断言（三章验收第一章）**
- [ ] 7.1 grep Login.vue `:rules="rules"` 存在
- [ ] 7.2 grep Login.vue `FormRules` / `FormInst` 类型引入存在
- [ ] 7.3 grep Login.vue `showMessageToast` 0 条命中（手动 if 段已删）
- [ ] 7.4 grep ArticleDetail `<n-avatar` 存在
- [ ] 7.5 grep ArticleDetail `router-link.*author` 存在

**任务 8：前端质量门禁**
- [ ] 8.1 `cd vue-web-ui ; pnpm install`（如无 node_modules 则装）
- [ ] 8.2 `cd vue-web-ui ; pnpm typecheck`（vue-tsc --noEmit 0 error，exit code 0 ✅）
- [ ] 8.3 `cd vue-web-ui ; pnpm build`（vite build 成功，dist 产物生成）
- [ ] 8.4 （可选）`cd vue-web-ui ; pnpm lint`（ESLint v9 缺配置为项目已有问题，不强制通过）

**任务 9：Git 主分支双提交规范**
- [ ] 9.1 主代码 commit（Commit 1）：
  - 首行：`feat(frontend): [B-P1-01+B-P1-02] 登录 rules 集成 Naive UI + 详情作者卡片 avatar+跳转补齐`
  - Body：`See openspec/specs/project-audit-issues/spec.md#b-p1-01` + `See openspec/specs/project-audit-issues/spec.md#b-p1-02`
  - 记录 hash `<hash1>`
- [ ] 9.2 回写 issues-checklist.md：
  - [ ] B-P1-01 行：`🔄 处理中` → `✅ 已修复待验`，实际工时 `~0.5d`，关联 commit `<hash1>`
  - [ ] B-P1-02 行：`🔄 处理中` → `✅ 已修复待验`，实际工时 `~0.3d`，关联 commit `<hash1>`
- [ ] 9.3 docs 回写提交（Commit 2）：
  - 首行：`docs(project-audit-issues): [B-P1-01+B-P1-02] 回写 fix-p1-frontend-k1-login-author checklist`
  - 记录 hash `<hash2>`

**任务 10：交付输出**
- [ ] 10.1 返回 commit hash pair：`<hash1>` (主代码) + `<hash2>` (docs)
- [ ] 10.2 返回 Login rules 清单（6 条明细）
- [ ] 10.3 返回 ArticleDetail 作者区代码片段（模板 + script 关键部分）
- [ ] 10.4 返回失败项列表（全部通过则 []）

---

**通用跨 AI 断点恢复 10 步自检工作流：**
1. 打开 `openspec/specs/project-audit-issues/spec.md` + `issues-checklist.md`
2. 查 B-P1-01/B-P1-02 行状态（🔄 / ✅）
3. 打开 `openspec/changes/fix-p1-frontend-k1-login-author/` 四件套
4. 本文件 tasks.md → 找第一条未勾选 `[ ]`
5. 勾选后 `git status` 确认变更范围
6. 勾完后质量门禁：pnpm typecheck + pnpm build
7. 主代码 commit（规范首行）
8. 更新 checklist hash 回写
9. docs commit 提交
10. 结束
