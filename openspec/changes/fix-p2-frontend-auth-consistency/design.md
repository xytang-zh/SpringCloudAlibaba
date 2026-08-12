# Design: Fix P2 Frontend Auth Consistency (B-P2-02 + B-P2-03 + B-P2-09)

## 1. Context（背景与约束）

### C1. 技术栈基线
- 前端框架：Vue 3.4 + `<script setup lang="ts">` + Pinia + Vue Router 4
- UI 库：Naive UI（n-card / n-form / n-button / message / dialog API）
- 工具包：`@sca/utils` 提供 `TOKEN_KEY = 'access_token'`、`REFRESH_TOKEN_KEY = 'refresh_token'`、`getToken/setToken/clearToken` 封装（读 localStorage）
- 路由：`/login` 登录页、`/home/password` 改密码页、`/article/:id` 文章详情
- TS 配置：`strict: true`，0 any 红线
- 构建：Vite + vue-tsc，质量门禁 `pnpm typecheck` 0 error + `pnpm build` exit 0

### C2. OpenSpec 红线（严格遵守）
1. **0 新增 npm 包**：只用原生 `storage` 事件 + `CustomEvent` + Vue `computed`，不装 BroadcastChannel/pinia-plugin-persistedstate 等
2. **TS strict 0 any**：显式类型，不用 `as any` / `: any` 绕开
3. **不写裸 catch**：`.catch((err) => { console.warn('xxx 失败:', err) })` 至少 `console.warn`
4. **不破坏 @sca/utils 封装**：getToken/setToken/clearToken 继续使用，Pinia 侧做同步而不是替换掉 utils 层
5. **与 L2/M1/M2 无重叠文件**：本 Change 仅改 `views/home/Password.vue`、`views/Login.vue`、`components/CommentPanel.vue`、`views/ArticleDetail.vue`、`store/user.ts`、`main.ts` 六文件，不动 Write/AuthorHome/request.ts 等其他 Change 文件

### C3. 项目现存上下文（探查后的事实基线）
- **Password.vue L49-51**：改密码 API 成功后已调用 `userStore.reset()` + `router.replace('/login')`，但**缺少**：① 多窗口 `CustomEvent('auth:logout')` 通知；② 跳登录带 `?reason=passwordChanged` 自定义文案；③ `reset()` 本身只清 Pinia + utils.clearToken，但其他窗口 Pinia 不受影响（B-P2-09 问题）
- **CommentPanel.vue L226-238**：`deleteComment()` 成功后仅 `await load()` 重载列表 + `message.success('评论已删除')`；组件 defineProps 只有 `articleId/articleTitle`，**没有** commentCount prop 也**没有** defineEmits 向父组件回传；ArticleDetail.vue L294 只传 `:article-id / :article-title`，未用 v-model:commentCount
- **stores/user.ts L15-134**：
  - `token = ref<string>(getToken())` 初始化时已读 localStorage ✓
  - `saveLogin()` 写 token Pinia + `setToken(bearer)` + refreshToken localStorage，roles/userInfo 只写 Pinia 不写 localStorage ✗（B-P2-09 根因）
  - `fetchUserInfo()` 写 userInfo/roles Pinia 不落盘 ✗
  - `reset()` 清 Pinia 全态 + `clearToken()` + removeItem refreshToken，但缺 removeItem userInfo 缓存 ✗
  - 对外**未暴露** `setToken / setRefreshToken / setUserInfo` 独立方法（只有 saveLogin/reset），导致 storage 事件监听无法只更新单个字段 ✗
- **main.ts**：无 storage 事件监听；只在 L36-38 登录态存在时 `ensureDynamicRoutes()`，不处理跨窗口同步
- **Login.vue**：无 `route.query.reason === 'passwordChanged'` banner 显示分支
- **ArticleDetail.vue**：详情页标题/正文/点赞/收藏区未展示 `article.commentCount`（评论计数只在 CommentPanel 内部标题 L247 `<span class="comment-panel__count">{{ total }}</span>` 显示），因此 B-P2-03 修复时需：① 给 CommentPanel 增加 emit 回传删除事件；② ArticleDetail 监听 comment-deleted 后若 article.commentCount 存在则 --

### C4. 部署与回滚
- 纯前端变更：Vite HMR 立即生效，无需后端重启
- 回滚方案：git revert 对应 commit hash，1 分钟恢复
- 存储键名兼容：保持原 `access_token / refresh_token`，新增 `user_info` 键（可选，仅当 fetchUserInfo 落盘）

## 2. Goals / Non-Goals

**Goals（本轮必须达成）**
- **G1 (B-P2-02)**：改密码 API 成功后 5 步闭环执行：清 localStorage → 清 Pinia → CustomEvent 多窗口通知 → 跳 `/login?reason=passwordChanged` → Login 页显示 info banner「密码已修改，请重新登录」
- **G2 (B-P2-03)**：删除评论成功后，CommentPanel 内部 `total.value--`（乐观更新，不必等 load）+ emit `comment-deleted` 给 ArticleDetail → ArticleDetail 若 `article.value?.commentCount` 存在则 `--`，且标题区评论计数用 `computed` 自动重算；CommentPanel 删除后仍保留 `await load()` 兜底拉真实值（含后端缓存刷新）
- **G3 (B-P2-09)**：stores/user.ts 暴露 `setToken/setRefreshToken/setUserInfo` 带去重判断的双向同步方法；fetchUserInfo/saveLogin/reset 全量走这三个 setter；main.ts 全局 addEventListener('storage') 监听 3 个 key，变化时调对应 setter；跨标签页 Tab1 登出 → Tab2 立即同步 Pinia 登录态清空
- **G4**：质量门禁 `cd vue-web-ui ; pnpm typecheck` 0 error + `pnpm build` exit 0 ✅
- **G5**：红线全满足：0 新增 npm 包、TS strict 0 any、无裸 catch

**Non-Goals**
- ❌ NG1：不调用后端 `/auth/logout` API（Password.vue 改密码场景只前端清，不增加后端依赖）
- ❌ NG2：不做 refreshToken 黑名单（后端职责），仅前端丢弃旧 rt
- ❌ NG3：不通量优化 CommentPanel 分页加载逻辑（本次只同步计数）
- ❌ NG4：不引入 BroadcastChannel / pinia-plugin-persistedstate（违反红线 0 新增包）
- ❌ NG5：不修改 request.ts 401 跳转 / token refresh 逻辑（独立 Change 已处理）

## 3. Decisions（重要设计决策）

### D1. B-P2-02：改密码走 logout 全量清 + CustomEvent + reason query
- **Rationale**：当前 Password.vue 已调 `userStore.reset()`，但 `reset()` 没触发其他窗口；用 `window.dispatchEvent(new CustomEvent('auth:logout'))` 在同一窗口通知其他组件 listener，`storage` 事件负责跨窗口（因为 localStorage removeItem 会触发其他窗口 storage）→ 双通道覆盖「同窗口其他组件 + 跨标签页」
- **Alternatives**：只靠 storage 事件 → 同窗口内不触发 storage 事件（MDN 规范），所以必须加 CustomEvent 双通道
- **Tradeoffs**：Login 加 query reason 分支，无 reason 时行为完全不变（向后兼容）

### D2. B-P2-03：CommentPanel emit `comment-deleted` 事件 + ArticleDetail 监听 article.commentCount--
- **探查事实**：ArticleDetail 没有单独显示评论计数标题（CommentPanel 内部显示 `{{ total }}`），但 `article.commentCount` 字段在 ArticleDetailVO 存在（点赞收藏都用了类似字段），所以仍需：
  1. CommentPanel 删完后 `total.value--`（乐观 + 不必等 load）
  2. emit `comment-deleted`，ArticleDetail 监听后如果有 commentCount 则减 1（为未来详情页标题直接展示评论数做准备）
  3. 仍保留 `await load()` 兜底拉真实数据（含后端缓存刷新），防乐观更新与后端不一致
- **Alternatives**：只调 load() 不 emit → 父组件完全感知不到（如果未来父组件要展示 count 必出错），违反「响应式同步」要求

### D3. B-P2-09：stores/user.ts 暴露独立 setter + 去重判断防死循环
- **Rationale**：storage 事件触发流程：Tab1 写 localStorage → Tab2 触发 storage → Tab2 调 `setToken(newValue)` → **setToken 内部必须先判断 `if (state.token.value === newVal) return` 去重**，否则 Tab2 setToken 又写 localStorage → 又触发 Tab1 storage → 死循环 ping-pong
- **Alternatives**：用「写操作来源标记」（写 localStorage 前设 flag，storage 回调检测 flag 跳过）→ 去重判断更简单直观，值相等就 return，无额外 flag 维护

### D4. B-P2-09：fetchUserInfo 结果落盘到 localStorage USER_INFO_KEY
- **Rationale**：刷新页面时 Pinia userInfo 会 null，但 localStorage 可以保留；配合 storage 事件：Tab1 fetchUserInfo 更新 userInfo localStorage → Tab2 storage 事件同步 Pinia userInfo → 跨窗口展示头像/昵称也一致
- **Tradeoffs**：增加 1 个 localStorage key `user_info`（约 200B JSON），可接受

### D5. main.ts 注册 storage listener 时机：在 `app.mount('#app')` 之后
- **Rationale**：需要 Pinia 先 `app.use(createPinia())`，`useUserStore()` 才能调用；mount 后调用最稳妥；listener 本身不阻塞渲染
- **Alternatives**：App.vue onMounted 注册 → 也行，但 main.ts 是全局入口，放这更直观且避免 App.vue 变臃肿

## 4. 三章两拍验收脚本（设计自检脚本）

### 4.1 第一章：静态结构断言（PowerShell 5）
```powershell
cd d:\WorkSpace\Projects\sca-fullstack-lab\vue-web-ui
# B-P2-02 断言
Get-Content src\views\home\Password.vue | Select-String -Pattern "auth:logout|passwordChanged"
# 预期 2+ 条命中（CustomEvent + router push query）
Get-Content src\views\Login.vue | Select-String -Pattern "reason.*passwordChanged|密码已修改"
# 预期 1+ 条命中（banner 显示）

# B-P2-03 断言
Get-Content src\components\CommentPanel.vue | Select-String -Pattern "comment-deleted|total.value--|emit"
# 预期 2+ 条命中（defineEmits + onDelete 后 emit + total--）
Get-Content src\views\ArticleDetail.vue | Select-String -Pattern "comment-deleted|commentCount"
# 预期 1+ 条命中（@comment-deleted 监听或 commentCount --）

# B-P2-09 断言
Get-Content src\store\user.ts | Select-String -Pattern "setToken|setRefreshToken|setUserInfo|initFromStorage"
# 预期 4+ 条命中（三个 setter + 初始化方法）
Get-Content src\store\user.ts | Select-String -Pattern "===.*return"
# 预期 2+ 条命中（setToken 等去重判断）
Get-Content src\main.ts | Select-String -Pattern "addEventListener.*storage|event.key.*access_token|event.key.*refresh_token|event.key.*user_info"
# 预期 2+ 条命中（storage listener + 至少一个 key 判断）
```

### 4.2 第二章：手工验证
#### B-P2-02 改密码强制登出
```
# 前置：已登录，打开两个标签页 Tab1 和 Tab2 同一账号
# 步骤 1：Tab1 进入 /home/password，填写原密码+符合规则的新密码，点「确认修改」
# 预期：
#   - Toast「密码修改成功，请重新登录」弹出
#   - 立即跳转到 /login?reason=passwordChanged
#   - Login 页顶部显示 info banner / toast：「密码已修改，请重新登录」
#   - localStorage 中 access_token / refresh_token 已为空或 null
#   - Pinia userStore.token === ''（Vue Devtools 可看）
# 步骤 2：切到 Tab2，点击任一需要登录操作（如点赞/发表评论）或按 F5 刷新
# 预期：
#   - 未刷新前：如果 UI 还显示头像（因为 DOM 还没重渲染），但操作会触发 401 → 跳登录
#   - 或：因 storage 事件监听已同步 Pinia → 头像立即变未登录态，顶栏显示「登录/注册」按钮
```

#### B-P2-03 删除评论后计数同步
```
# 步骤 1：进入文章详情页，确认评论区标题显示「评论 5」（5 为实际总数）
# 步骤 2：找到自己评论（可删），点删除 → 二次确认
# 预期：
#   - Toast「评论已删除」
#   - 评论列表立即从 5 条变 4 条
#   - 标题区评论计数同步从「评论 5」变「评论 4」（不必等 reload）
#   - 分页 total.value 也为 4（如可见分页器）
# 步骤 3：刷新页面
# 预期：评论数仍为 4（后端值也对，防缓存问题已被 load() 兜底）
```

#### B-P2-09 跨标签页登录态一致
```
# 前置：同一浏览器开两个 Tab（Tab1 / Tab2）都登录同一账号，都进入个人中心
# 步骤 1：Tab1 点右上角头像下拉 → 退出登录
# 预期：
#   - Tab1 退出后跳首页或登录页，localStorage token 清空
#   - 立即切 Tab2（**不要刷新**）：检查右上角头像区
#   - 预期：头像消失，变为「登录/注册」按钮（因 storage 事件已同步 Pinia）
#   - 在 Tab2 地址栏手动输入 /home/profile
#   - 预期：路由守卫检测到 token 空 → 跳 /login
# 步骤 2（反向）：Tab1 登录成功
# 预期：切 Tab2 手动刷新前，顶栏显示登录态按钮可能未全变，但输入 /home/profile 能进（守卫通过）
```

### 4.3 第三章：质量门禁
```powershell
cd d:\WorkSpace\Projects\sca-fullstack-lab\vue-web-ui
# 如无 node_modules 先安装
if (-not (Test-Path node_modules)) { pnpm install --frozen-lockfile }
pnpm typecheck    # vue-tsc --noEmit → exit code 0，0 error
pnpm build        # vite build → exit code 0，dist 产物生成
```
