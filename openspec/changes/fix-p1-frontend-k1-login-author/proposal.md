# Proposal: Fix P1 Frontend K1 Login + Author (B-P1-01 + B-P1-02)

## 1. Why（问题/机会陈述）

### B-P1-01：登录表单未集成 Naive UI rules 校验，全手动 if 判断

| 字段 | 内容 |
|------|------|
| **根因（一句话）** | `Login.vue` 提交方法内写了一长串手动 `if/else` 校验（username 必填/长度/字母数字、password 必填/长度/大小写数字特殊、captcha 必填/4位、rememberMe），未使用 Naive UI `<n-form :rules="rules">` 声明式校验能力 |
| **当前表现** | 每个字段校验失败时用 `window.showMessageToast` / `$message.error` 弹单条 toast，提示分散；formItem 下无红字行内提示；重复点击提交会重复 toast；校验失败时仍可能进入 submitForm API 调用分支 |
| **预期表现** | 用 Naive UI 内置 `required + min + max + pattern + message` 规则，行内红字在 formItem 下直接提示，提交按钮走 `formRef.value.validate().then().catch()`，失败时集中 `message.error('请检查输入')`，校验通过才调 submitForm |
| **影响面** | 登录页体验差、易漏校验、维护成本高（改规则要动 if/else 长串） |

### B-P1-02：文章详情页作者信息缺失（头像占位 + 不跳转）

| 字段 | 内容 |
|------|------|
| **根因（一句话）** | `ArticleDetail.vue` 作者区仅渲染 `article.author` 字符串名字，无 `<n-avatar>` 组件（avatar 为空时无 fallback），无 `<router-link>` 跳作者主页，缺少 bio 简介展示 |
| **当前表现** | 进入文章详情，作者信息是纯文本，点击无反应；avatar 为 null 时直接崩或空占位无首字母回退 |
| **预期表现** | 作者区有头像（avatar 为 null/空串时用 `n-avatar` fallback 首字母或默认图标），头像+名字包 `<router-link :to="`/author/${authorId}`">` 跳作者主页，作者简介 bio 在名字下展示；优先用 article.author 上已带字段，缺则 `socialRpcService.getUserBrief(authorId)` 拉 1 次 |
| **影响面** | 用户无法从详情页进入作者主页看更多文章，作者信息不完整，avatar 为空时视觉体验差 |

## 2. What Changes（变更范围）

### 2.1 B-P1-01 Login.vue 改动
1. `<n-form>` 标签加 `:model="form" :rules="rules" ref="formRef"`
2. 新增 `const formRef = ref<FormInst | null>(null)`（Naive UI FormInst 类型）
3. 新增 `rules` 对象，按手动 if 六条翻译为 Naive UI 声明式规则：
   - username：required（必填）+ min(3) + max(20) + pattern(/^[a-zA-Z0-9_]+$/)（字母数字下划线）
   - password：required + min(8) + max(32) + pattern(/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[@$!%*?&])[A-Za-z\d@$!%*?&]{8,}$/)（大小写+数字+特殊）
   - captcha：required + min(4) + max(4) + pattern(/^[a-zA-Z0-9]{4}$/)（4位字母数字）
   - rememberMe：类型 boolean（无需校验，仅表单绑定）
4. 删除提交方法内整段手动 `if/else` 校验（含 showMessageToast 调用）
5. 提交按钮逻辑改为 `formRef.value?.validate().then(() => submitForm()).catch(() => message.error('请检查输入'))`
6. 不破坏 request.ts 错误拦截格式（submitForm API 调用逻辑保持不变）

### 2.2 B-P1-02 ArticleDetail.vue + AuthorHome.vue 改动
1. ArticleDetail.vue 作者区重构：
   - 引入 `<n-avatar>` 组件，`src` 绑定 `authorBrief.avatar`，fallback 用名字首字母或默认人型图标
   - 头像 + 作者名用 `<router-link :to="`/author/${authorId}`">` 包裹
   - 作者简介 bio 在名字下一行展示（`text-text3 text-sm`）
   - 优先读 `article.author?.avatar / nickname / bio`，有则直接用；无则 onMounted 调 `socialRpcService.getUserBrief(article.authorId)` 一次，结果存 `authorBrief` 响应式对象
2. AuthorHome.vue 对齐：确认作者区 avatar/bio 展示与 ArticleDetail 风格一致（避免跳转后视觉跳变）

## 3. Capabilities（新/增强能力）

### B-P1-01
- 登录表单 3 个字段 6 条规则，行内红字即时提示（blur/change 触发）
- 校验失败不调 submitForm，仅弹 1 条集中 toast，避免重复提示
- 规则集中在 `rules` 对象，维护时改一处即可

### B-P1-02
- 文章详情页作者头像有 fallback（avatar=null 时不崩）
- 点击作者头像/名字 → 路由 push 到 `/author/:id`
- 作者简介 bio 展示在详情页作者区
- 作者信息数据来源统一：article.author 字段优先，兜底 RPC 拉取 1 次

## 4. Impact（影响面）

| 模块 | 影响程度 | 兼容性 | 说明 |
|------|----------|--------|------|
| Login.vue | 中 | 无破坏性 | 仅改校验方式，submitForm 成功后跳转逻辑不变；字段名/form 绑定不变 |
| ArticleDetail.vue | 中 | 无破坏性 | 作者区 DOM 结构新增 n-avatar + router-link；article 数据来源不变 |
| AuthorHome.vue | 小 | 无破坏性 | 若已用 n-avatar/router-link，则只调整间距风格对齐 |
| socialRpcService | 小 | 无破坏性 | ArticleDetail 缺 author 字段时才调 getUserBrief，已有字段不触发 RPC |

## 5. Non-Goals（明确不做）

1. ❌ B-P1-01：不修改 submitForm API 参数结构、不修改登录成功跳转逻辑、不修改 request.ts 错误拦截
2. ❌ B-P1-01：不新增字段（邮箱/手机号登录等）、不切换登录方式
3. ❌ B-P1-02：不修改文章内容渲染、不修改评论区、不新增关注按钮（那是 B-P2-01 范畴）
4. ❌ B-P1-02：不做 getUserBrief 结果本地长期缓存（本次仅组件内缓存，卸载即丢）
5. ❌ 不通量替换其他页面的手动校验（本次只动 Login.vue，同视图族内）
