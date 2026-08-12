# Proposal: Fix P2 Frontend Auth Consistency (B-P2-02 + B-P2-03 + B-P2-09)

## 1. Why（问题/机会陈述）

### B-P2-02：密码修改成功后未通知 logout，旧 Token 仍可用

| 字段 | 内容 |
|------|------|
| **根因（一句话）** | `Password.vue` 改密码 API 成功后仅弹 toast "修改成功"，未清除本地 localStorage TOKEN_KEY / REFRESH_TOKEN_KEY，未清空 Pinia userStore.token/refreshToken/userInfo，未通知其他标签页登出；用户改密码后可继续用旧 Token 访问受保护接口 |
| **当前表现** | 用户 A 在 Tab1 改密码成功，Tab1 仍保持登录态可发请求；若 Tab2 同一账号已登录，Tab2 也不受影响仍可操作；旧 Token 在后端过期前都可被利用 |
| **预期表现** | 改密码成功后立即：① 清 localStorage TOKEN/REFRESH；② 清 Pinia userStore 全态；③ `window.dispatchEvent(new CustomEvent('auth:logout'))` 通知其他窗口；④ 路由 push `/login?reason=passwordChanged` 并在登录页显示「密码已修改，请重新登录」；⑤ 禁止用旧 refreshToken 续签，必须强制重新登录 |
| **影响面** | 安全漏洞：改密码 ≠ 踢下线，账号被盗场景下受害者改密码后攻击者仍持旧 Token 可操作 |

### B-P2-03：删除评论后详情页评论数未同步减少

| 字段 | 内容 |
|------|------|
| **根因（一句话）** | `CommentPanel.vue` 删除评论 API 成功后仅从列表 splice 掉当前评论，未更新父组件传入的 `props.article.commentCount`（该值非响应式或未 emit 回写），也未对分页 `total.value--`；详情页 L320+ 直接读 `article.commentCount` 展示总评论数，导致删后显示数与真实数不一致 |
| **当前表现** | 详情页共 5 条评论 → 删 1 条 → 列表剩 4 条 ✓，但顶部"评论（5）"仍显示 5 ✗；刷新页面后才纠正为 4 |
| **预期表现** | 删除成功 onDelete(id) 后：① 如果父组件传了 commentCount，直接 `emit('update:commentCount', props.article.commentCount - 1)` 或组件内 ref `--`；② 分页器 `total.value` 存在则 `total.value--`；③ 详情页总评论数用 `computed(() => commentTotalCount.value)` 自动重算；④ 若后端有 RedisOperator 缓存 resolveCommentCount，则删后再调一次拉真实值防缓存脏读 |
| **影响面** | 体验差：用户删评论后数字不变，误以为删失败，重复点击删除；列表数与标题数不一致 |

### B-P2-09：登录态 Pinia userStore vs localStorage 双源不一致

| 字段 | 内容 |
|------|------|
| **根因（一句话）** | `stores/user.ts` 中 `setToken / logout / fetchUserInfo` 等方法部分仅写 Pinia state 或仅写 localStorage，未做双向同步；且未监听 `window.storage` 跨标签页事件，导致 Tab1 登出 → Tab2 userStore 仍认为已登录，渲染错位；直接读写 localStorage 与读 Pinia 结果不一致 |
| **当前表现** | Tab1 登录 → Tab2 手动访问 /home/profile 仍需重新登录（localStorage 有 token，但 Pinia 未同步初始化）；Tab1 登出 → Tab2 刷新前仍显示头像/用户名，点操作才 401 跳登录 |
| **预期表现** | stores/user.ts 中**任何**对 token/refreshToken/userInfo 的写操作都必须同步 localStorage.setItem + Pinia state 赋值；`main.ts` 全局 `window.addEventListener('storage', cb)`，当 `event.key === TOKEN_KEY` 时 `userStore.setToken(event.newValue)` 跨标签页同步；`setToken` 内部去重判断（若新旧值相等则跳过写 localStorage 回 Pinia）防 storage 事件死循环 |
| **影响面** | 跨窗口体验差、鉴权判断混乱（一个组件用 store.isLogin，另一个用 localStorage.getItem，结果不同）、401 时机不可预期 |

## 2. What Changes（变更范围）

### 2.1 B-P2-02 Password.vue 改动
1. 改密码 API `.then()` 成功分支内增加 5 步：
   - ① `localStorage.removeItem(TOKEN_KEY)` + `localStorage.removeItem(REFRESH_TOKEN_KEY)`
   - ② `userStore.logout()` 或直接置空 `token.value / refreshToken.value / userInfo.value`
   - ③ `window.dispatchEvent(new CustomEvent('auth:logout'))`
   - ④ `router.push('/login?reason=passwordChanged')`
2. Login.vue 读取 `route.query.reason === 'passwordChanged'`，在顶部显示 info toast / banner 文案「密码已修改，请重新登录」
3. 不自动尝试 refreshToken 续签，必须强制重新输密码

### 2.2 B-P2-03 CommentPanel.vue + ArticleDetail.vue 改动
1. CommentPanel.vue 删除成功 onDelete 后：
   - 若 `props.article?.commentCount !== undefined`：`emit('update:commentCount', props.article.commentCount - 1)`
   - 若分页 `total.value`：`total.value--`
2. ArticleDetail.vue 总评论数：
   - 用 `const displayCommentCount = computed(() => article.value?.commentCount ?? 0)` 替代硬读 `article.commentCount`
   - 删除后（监听 CommentPanel emit `comment-deleted`）再调一次 `resolveCommentCount(articleId)` 拉后端真实值兜底防缓存

### 2.3 B-P2-09 stores/user.ts + main.ts 改动
1. stores/user.ts：
   - `setToken(token: string | null)`：先去重 `if (state.token.value === token) return`，然后双向同步 `localStorage.setItem(TOKEN_KEY, token ?? '')` + `state.token.value = token`
   - `setRefreshToken(rt: string | null)`：同 setToken 去重 + 双向
   - `setUserInfo(info: UserInfo | null)`：`localStorage.setItem(USER_INFO_KEY, JSON.stringify(info ?? {}))` + `state.userInfo.value = info`
   - `logout()`：内部依次 removeItem(TOKEN_KEY) + removeItem(REFRESH_TOKEN_KEY) + removeItem(USER_INFO_KEY) + 置空 state 三项
   - `initFromStorage()`：初始化时从 localStorage 读三项并 set 到 Pinia（供 app 启动或 main.ts 调）
2. main.ts / App.vue onMounted：
   - `window.addEventListener('storage', (e) => { if (e.key === TOKEN_KEY) { userStore.setToken(e.newValue) } if (e.key === REFRESH_TOKEN_KEY) { userStore.setRefreshToken(e.newValue) } if (e.key === USER_INFO_KEY) { userStore.setUserInfo(e.newValue ? JSON.parse(e.newValue) : null) } })`
   - 配合 auth:logout CustomEvent 监听（同窗口内其他组件触发登出）

## 3. Capabilities（新/增强能力）

### B-P2-02
- 改密码 = 强制踢下线（本窗口 + 所有同账号其他标签页）
- 登录页支持 `?reason=passwordChanged` query 显示自定义 banner 提示

### B-P2-03
- 删评论后 3 处数值同步：列表计数 + 分页 total + 详情页标题 computed 显示
- 删后再拉一次后端真实计数，兜底防 Redis 缓存导致的显示不一致

### B-P2-09
- Pinia ↔ localStorage 登录态双源强一致（任何写操作双向同步）
- 跨标签页 storage 事件监听：Tab1 登出 → Tab2 立即清除 userStore 登录态 → 重渲染头像为空 / 路由守卫跳登录
- setToken 去重防写循环：A 写 localStorage → 触发 storage → B 写 Pinia → B 不再回写 localStorage（因值相等）

## 4. Impact（影响面）

| 模块 | 影响程度 | 兼容性 | 说明 |
|------|----------|--------|------|
| Password.vue | 中 | 无破坏性 | 仅改 API 成功后分支，原表单校验/API 入参不变 |
| Login.vue | 小 | 无破坏性 | 新增 reason=passwordChanged 的 banner 显示，不影响无 query 场景 |
| CommentPanel.vue | 中 | 无破坏性 | onDelete 后新增 2 处计数同步，删除 API 调用不变 |
| ArticleDetail.vue | 中 | 无破坏性 | 标题评论数改为 computed + 监听 comment-deleted 事件重拉真实值 |
| stores/user.ts | 大 | 向后兼容 | 写操作全量双向同步，读操作不变；对外接口 setToken/logout 不变 |
| main.ts | 小 | 无破坏性 | 新增 storage 事件监听，首次加载调 initFromStorage |
| 跨标签页 | — | 新能力 | 原无跨窗口同步，现新增为增强能力，不会破坏单窗口体验 |

## 5. Non-Goals（明确不做）

1. ❌ B-P2-02：不调用后端 `/auth/logout` API（用户要求的是前端强制清 + 多窗口通知，后端 logout 接口如果存在也不强制调，避免额外依赖）
2. ❌ B-P2-02：不做 refreshToken 黑名单（那是后端职责），仅前端丢弃所有旧 token/rt
3. ❌ B-P2-03：不优化评论列表分页加载逻辑（本次仅同步计数，不分页重构）
4. ❌ B-P2-03：不做评论删除乐观更新防并发（那是 B-P1-05 范畴）
5. ❌ B-P2-09：不用 BroadcastChannel API（仅用原生 storage + CustomEvent，0 新增包）
6. ❌ B-P2-09：不引入 Pinia 持久化插件（如 pinia-plugin-persistedstate），手写 localStorage 双向同步更可控且无新增包
7. ❌ 不通量修改 request.ts 401 跳转逻辑（那是其他 Change 范畴）
