# Design: Fix P1 Frontend K1 Login + Author (B-P1-01 + B-P1-02)

## 1. Context（背景与约束）

### C1. 技术栈基线
- 前端框架：Vue 3.4 + `<script setup lang="ts">` + Pinia + Vue Router 4
- UI 库：Naive UI（`n-form` / `n-form-item` / `n-input` / `n-avatar` / `message` API）
- 路由：`/login` 登录页、`/article/:id` 文章详情、`/author/:id` 作者主页
- RPC 层：`socialRpcService.getUserBrief(userId: string | number)` 已封装在 `@sca/rpc` 或 `src/api`（探查确认位置）
- TS 配置：`strict: true`，0 any 红线
- 构建：Vite + vue-tsc，质量门禁 `pnpm typecheck` 0 error

### C2. OpenSpec 红线（严格遵守）
1. **不新增 npm 包**：只用项目已有 `naive-ui` + `vue-router`，不装 `yup` / `zod` / `vee-validate` 等
2. **TS strict 0 any**：`ref<FormInst | null>(null)` 显式类型，不用 `any` 断言绕开
3. **Vue SFC 不写裸 catch**：`.catch((err) => { console.warn(err); message.error('xxx') })`，至少 `console.warn`
4. **不破坏 Change E request.ts 错误拦截**：submitForm API 调用格式/入参/出参不改动，仅在 validate 通过后再调
5. **避免与 K2/K3 冲突**：本 Change 仅改 Login.vue / ArticleDetail.vue / AuthorHome.vue，不动 Write.vue / AuthorHome 的其他块

### C3. 项目现存上下文
- Login.vue 现有手动 if 校验 6 条：username 必填 3-20 字母数字、password 必填 8-32 大小写数字特殊、captcha 必填 4 位、rememberMe boolean 绑定
- ArticleDetail.vue 作者卡片区当前大概率只有纯文本名字，无 avatar 组件、无 router-link、无 bio
- AuthorHome.vue 已有从 URL 读 id 加载作者信息逻辑，仅需对齐 avatar fallback 风格

### C4. 部署与回滚
- 纯前端变更：Vite HMR 立即生效，无需后端重启
- 回滚方案：git revert 对应 commit hash，1 分钟恢复

## 2. Goals / Non-Goals

**Goals（本轮必须达成）**
- G1（B-P1-01）：Login.vue `rules` 对象对齐 6 条手动校验，`<n-form>` 带 `:model :rules ref`，validate() 走通，手动 if 段整段删除
- G2（B-P1-01）：用户名空 / 密码 123 提交 → formItem 红字 + 不调 submitForm + 集中 message.error("请检查输入")
- G3（B-P1-02）：ArticleDetail 作者区有 n-avatar（null 有 fallback） + 头像/名字 router-link 跳 /author/:id + bio 展示
- G4（B-P1-02）：article.author 字段优先，缺则 socialRpcService.getUserBrief 拉 1 次，不重复请求
- G5：质量门禁 `pnpm typecheck` 0 error + `pnpm build` 产物生成

**Non-Goals**
- NG1：不写单测（无 Vitest/Playwright 用例要求）
- NG2：不做登录验证码图片刷新、不换加密算法
- NG3：不做作者主页动态参数 id 变化重新加载（那是 B-P1-08）
- NG4：不做关注状态刷新（那是 B-P2-01）

## 3. Decisions（重要设计决策）

**D1. B-P1-01：用 Naive UI 内置表单校验（非第三方库）**
- Rationale：项目已用 Naive UI，内置 `FormRules` 类型 + `required/min/max/pattern/message/trigger` 全支持，零新增依赖，类型安全
- Alternatives：装 zod + vee-validate → 新增 2 个 npm 包（违反红线 1）
- Tradeoffs：正则 pattern 规则写起来稍长，但一次写对后续维护无额外成本

**D2. B-P1-01：validate().then().catch() 结构，catch 至少 console.warn**
- Rationale：红线要求不能写裸 catch；失败集中弹 1 条 toast 避免多字段重复 toast
- Alternatives：`if (!(await validate())) { }` → 也行，但 Naive UI validate 返回 Promise，then/catch 更贴合文档写法

**D3. B-P1-02：数据来源优先级 article.author > socialRpcService.getUserBrief**
- Rationale：减少不必要的 RPC 调用；详情 API 若返回 author 嵌套对象直接用，缺字段再补拉
- Alternatives：强制每次都 getUserBrief → 对后端有不必要压力，且字段重复

**D4. B-P1-02：avatar fallback 用 n-avatar #fallback 插槽显示首字母**
- Rationale：Naive UI n-avatar 内置 fallback 插槽机制，avatar 加载失败/null 时自动展示；首字母从 nickname/username 取 `charAt(0).toUpperCase()`
- Alternatives：用默认图标 → 视觉上首字母更个性化、区分度更高

**D5. B-P1-02：头像 + 名字共用一个 router-link 包裹（非两个独立 link）**
- Rationale：避免 DOM 嵌套过深；用户点击头像/名字任意位置都跳，体验一致

## 4. 三章两拍验收脚本（设计自检脚本）

### 4.1 第一章：静态结构断言
```powershell
cd d:\WorkSpace\Projects\sca-fullstack-lab\vue-web-ui
# 断言 1：Login.vue 含 :rules="rules"
Get-Content src\views\Login.vue | Select-String -Pattern ":rules="
# 断言 2：Login.vue 含 rules = reactive<FormRules>(...) 或 ref<FormRules>
Get-Content src\views\Login.vue | Select-String -Pattern "rules.*FormRules|rules.*required|rules.*pattern"
# 断言 3：Login.vue 无 showMessageToast 手动校验调用（已删除）
Get-Content src\views\Login.vue | Select-String -Pattern "showMessageToast"
# 预期：0 条命中（已删除手动校验段）
# 断言 4：ArticleDetail.vue 含 <router-link.*author
Get-Content src\views\ArticleDetail.vue | Select-String -Pattern "router-link.*author"
# 断言 5：ArticleDetail.vue 含 <n-avatar
Get-Content src\views\ArticleDetail.vue | Select-String -Pattern "<n-avatar"
```

### 4.2 第二章：手工验证
#### B-P1-01 验收用例
```
# 步骤 1：浏览器打开 /login
# 步骤 2：用户名留空，密码=123，点提交
# 预期：用户名 formItem 下红字"请输入用户名"；密码 formItem 下红字"密码至少8位/需包含大小写数字特殊字符"
#       不调 submitForm（Network 面板无 /auth/login 请求）；顶部弹 1 条 message.error("请检查输入")

# 步骤 3：用户名=ab，密码=12345678，点提交
# 预期：用户名红字"用户名长度需3-20位"或匹配字母数字

# 步骤 4：填写正确 6 条规则全部通过后，点提交
# 预期：Network 面板出现 /auth/login 请求，成功后跳对应页面
```

#### B-P1-02 验收用例
```
# 步骤 1：进入任意文章详情页 /article/:id
# 步骤 2：检查作者区
# 预期：有 n-avatar 组件（avatar null 时显示首字母 fallback，不崩白屏）
#       作者名在 avatar 旁，头像+名字是可点击链接（鼠标悬停 cursor:pointer）

# 步骤 3：点击作者头像或名字
# 预期：路由 push 到 /author/:id，进入作者主页

# 步骤 4：检查作者简介 bio
# 预期：在作者名下方出现 bio 文本（有则显示完整，无则显示空或"暂无简介"占位）
```

### 4.3 第三章：质量门禁
```powershell
cd d:\WorkSpace\Projects\sca-fullstack-lab\vue-web-ui
pnpm install      # 如无 node_modules
pnpm typecheck    # vue-tsc --noEmit → exit code 0，0 error
pnpm build        # vite build 成功，dist/ 产物生成
```
