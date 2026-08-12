# Tasks: Fix P2 Frontend Auth Consistency (B-P2-02 + B-P2-03 + B-P2-09)

## 任务 1：OpenSpec Change 骨架（四件套）
- [x] 1.1 创建 `openspec/changes/fix-p2-frontend-auth-consistency/` 目录
- [x] 1.2 创建 `.openspec.yaml`（skip_specs=true + specs=project-audit-issues + goal 描述 B-P2-02/03/09）
- [x] 1.3 创建 `proposal.md`（三 Bug Why/What/Capabilities/Impact/Non-Goals）
- [x] 1.4 创建 `design.md`（Context + Goals/Non-Goals + D1~D5 + 三章验收脚本）
- [x] 1.5 创建 `tasks.md`（本文件）

## 任务 2：issues-checklist.md 状态流转 ⏳ → 🔄
- [x] 2.1 B-P2-02 行：`⏳ 待处理` → `🔄 处理中`，认领人 `Trae`，解决版本 `fix-p2-frontend-auth-consistency`
- [x] 2.2 B-P2-03 行：`⏳ 待处理` → `🔄 处理中`，认领人 `Trae`，解决版本 `fix-p2-frontend-auth-consistency`
- [x] 2.3 B-P2-09 行：`⏳ 待处理` → `🔄 处理中`，认领人 `Trae`，解决版本 `fix-p2-frontend-auth-consistency`

## 任务 3：B-P2-09 先行（stores/user.ts 双源一致 + setter 去重）
- [ ] 3.1 定义常量 `USER_INFO_KEY = 'user_info'`（与 TOKEN_KEY/REFRESH_TOKEN_KEY 同风格）
- [ ] 3.2 新增内部 state `refreshToken = ref<string>(getRefreshToken() ?? '')`（原只有 localStorage，现 Pinia 也维护一份）
- [ ] 3.3 新增 action `setToken(val: string | null)`：
  - 去重：`if (token.value === (val ?? '')) return`
  - 双向：`token.value = val ?? ''` + `val ? setToken(val) : clearToken()`（复用 @sca/utils）
- [ ] 3.4 新增 action `setRefreshToken(val: string | null)`：
  - 去重：`if (refreshToken.value === (val ?? '')) return`
  - 双向：`refreshToken.value = val ?? ''` + `val ? setRefreshToken(val) : removeItem(refresh_token)`（复用 @sca/utils 已提供 setRefreshToken）
- [ ] 3.5 新增 action `setUserInfo(info: UserInfoVO | null)`：
  - 序列化 JSON：`const serialized = info ? JSON.stringify(info) : ''`
  - 去重：先读 localStorage `USER_INFO_KEY`，若当前值与新 serialized 相等且 `userInfo.value` 深等值则 return（简化版：用 serialized 判断即可）
  - 双向：`userInfo.value = info` + `localStorage.setItem(USER_INFO_KEY, serialized)`（空串就 removeItem）
- [ ] 3.6 重构 `saveLogin(data: LoginVO)`：
  - bearer 处理不变
  - 调 `setToken(bearer)` 替代原直接赋值 + setToken
  - 调 `setRefreshToken(data.refreshToken ?? null)` 替代原直接 setItem
  - roles.value 直接赋值（roles 不落盘，刷新靠 fetchUserInfo 重拉）
  - 调 `setUserInfo({ id, username, nickname, avatar })` 替代原直接赋值
- [ ] 3.7 重构 `fetchUserInfo()`：
  - 拉完 me 后调 `setUserInfo(res)`（而非直接赋值 userInfo.value = res）
  - roles 仍直接赋值并 filter
- [ ] 3.8 重构 `reset()`：
  - 调 `setToken(null)` + `setRefreshToken(null)` + `setUserInfo(null)`（三个 setter 统一清 localStorage + Pinia）
  - 剩余 roles/menus/profile ref 仍直接置空（不落盘无需 setter）
  - **不要**重复调 clearToken()（已由 setToken(null) 内部处理）
- [ ] 3.9 对外 return 中新增导出 `setToken, setRefreshToken, setUserInfo, refreshToken`（供 main.ts / 其他组件用）
- [ ] 3.10 红线检查：TS strict 0 any、无裸 catch、0 新增包

## 任务 4：B-P2-09 main.ts 全局 storage 事件监听
- [ ] 4.1 从 `@/store/user` 引入 `useUserStore`，从 `@sca/utils` 引入常量名（或直接写字符串 `'access_token' / 'refresh_token'` 配合 stores 里 `USER_INFO_KEY`，保持一致）
- [ ] 4.2 在 `app.mount('#app')` **之后**注册 listener（确保 Pinia 已 use）：
  ```ts
  window.addEventListener('storage', (e: StorageEvent) => {
    const userStore = useUserStore()
    if (e.key === 'access_token') {
      userStore.setToken(e.newValue ?? null)
    } else if (e.key === 'refresh_token') {
      userStore.setRefreshToken(e.newValue ?? null)
    } else if (e.key === 'user_info') {
      try {
        const parsed = e.newValue ? (JSON.parse(e.newValue) as UserInfoVO) : null
        userStore.setUserInfo(parsed)
      } catch (err) {
        console.warn('storage 事件 user_info JSON 解析失败:', err)
        userStore.setUserInfo(null)
      }
    }
    // 同步 ensureDynamicRoutes：登出后 token 变空不影响，登录后 token 非空 ensure
    if (userStore.token) {
      ensureDynamicRoutes()
    }
  })
  ```
- [ ] 4.3 同窗口内 `auth:logout` CustomEvent 监听（同窗口内 storage 事件不触发，用 CustomEvent 补）：
  ```ts
  window.addEventListener('auth:logout', () => {
    const userStore = useUserStore()
    userStore.reset()
  })
  ```
- [ ] 4.4 红线检查：裸 catch 至少 console.warn、类型显式无 any

## 任务 5：B-P2-02 Password.vue 改密码强制登出 5 步
- [ ] 5.1 API `.then()` 成功分支内按顺序执行：
  1. 保留原 `message.success('密码修改成功，请重新登录')`
  2. 调 `userStore.reset()`（已由 B-P2-09 重构为双清 localStorage + Pinia）
  3. **新增**：`window.dispatchEvent(new CustomEvent('auth:logout'))`（通知同窗口内其他 listener，如 main.ts 已注册会同步 reset 一次，reset 幂等无碍）
  4. **修改**：原 `router.replace('/login')` → `router.replace({ path: '/login', query: { reason: 'passwordChanged' } })`
- [ ] 5.2 红线检查：try/finally 保留 submitting 置位、无裸 catch、TS strict 0 any

## 任务 6：B-P2-02 Login.vue 支持 reason=passwordChanged banner
- [ ] 6.1 引入 `useRoute`（如未引入，现已有 `const route = useRoute()` L19）
- [ ] 6.2 新增 onMounted / watch 组合：检测 `route.query.reason === 'passwordChanged'` 时显示 `message.info('密码已修改，请重新登录')`
  ```ts
  watch(
    () => route.query.reason,
    (val) => {
      if (val === 'passwordChanged') {
        message.info('密码已修改，请重新登录')
      }
    },
    { immediate: true }
  )
  ```
- [ ] 6.3 红线检查：immediate watch 首次进入 login 带 reason 立即弹、不带 reason 完全不影响原登录页

## 任务 7：B-P2-03 CommentPanel.vue 删除评论同步计数
- [ ] 7.1 增加 `defineEmits` 定义：
  ```ts
  const emit = defineEmits<{
    (e: 'comment-deleted'): void
  }>()
  ```
- [ ] 7.2 重构 `deleteComment(comment)`：
  - L232-234 原 `await commentApi.deleteComment(comment.id)` → `message.success` → `await load()`
  - **新增（在 message.success 之后 await load 之前）**：
    ```ts
    // 乐观更新计数
    if (total.value > 0) {
      total.value--
    }
    emit('comment-deleted')
    ```
  - 仍保留 `await load()` 兜底拉真实值（覆盖 Redis 缓存刷新）
- [ ] 7.3 红线检查：total > 0 才 -- 防负值、无裸 catch

## 任务 8：B-P2-03 ArticleDetail.vue 同步 commentCount
- [ ] 8.1 ArticleDetail 当前没有独立展示评论计数（CommentPanel 内部展示），但仍需响应同步：
  - 在 `<CommentPanel v-if="article"...>` 上增加事件监听：
    ```vue
    <CommentPanel
      v-if="article"
      :article-id="article.id"
      :article-title="article.title"
      @comment-deleted="onCommentDeleted"
    />
    ```
- [ ] 8.2 新增事件处理方法（script setup）：
  ```ts
  function onCommentDeleted() {
    if (article.value && typeof article.value.commentCount === 'number' && article.value.commentCount > 0) {
      article.value.commentCount--
    }
  }
  ```
  > 说明：虽然当前 ArticleDetail 模板没显示 count，但字段存在且响应式，同步后保证未来加显示时开箱即用；也与 proposal「如果父组件 props.article 传来 commentCount 同步 --」要求对齐。
- [ ] 8.3 红线检查：commentCount 类型/边界判断（number 且 >0 才 --）

## 任务 9：静态断言（三章验收第一章）
- [ ] 9.1 PowerShell grep Password.vue `auth:logout` + `passwordChanged` 均有命中
- [ ] 9.2 PowerShell grep Login.vue `passwordChanged` / `密码已修改` 命中
- [ ] 9.3 PowerShell grep CommentPanel.vue `emit.*comment-deleted` + `total.value--` 命中
- [ ] 9.4 PowerShell grep stores/user.ts `setToken.*return` / `setRefreshToken.*return` / `setUserInfo.*return` 去重判断命中
- [ ] 9.5 PowerShell grep main.ts `addEventListener.*storage` 命中

## 任务 10：前端质量门禁（严格 PowerShell 5，用 ; 分隔）
- [ ] 10.1 `cd d:\WorkSpace\Projects\sca-fullstack-lab\vue-web-ui`
- [ ] 10.2 如无 node_modules：`pnpm install --frozen-lockfile`
- [ ] 10.3 `pnpm typecheck` → 0 error / exit 0
- [ ] 10.4 `pnpm build` → exit 0 + dist/ 生成

## 任务 11：Git 主分支双提交规范
- [ ] 11.1 主代码 commit（Commit 1）：
  - 首行：`fix(frontend): [B-P2-02+B-P2-03+B-P2-09] 改密码强制登出+删评论数同步+Pinia-localStorage双源一致`
  - Body：`See openspec/specs/project-audit-issues/spec.md#b-p2-02` + 换行 `See openspec/specs/project-audit-issues/spec.md#b-p2-03` + 换行 `See openspec/specs/project-audit-issues/spec.md#b-p2-09`
  - 记录 hash `<hash1>`
- [ ] 11.2 回写 issues-checklist.md：
  - [ ] B-P2-02 行：`🔄 处理中` → `✅ 已修复待验`，实际工时 `0.3d`，关联 commit `<hash1>`，解决版本 `fix-p2-frontend-auth-consistency`
  - [ ] B-P2-03 行：`🔄 处理中` → `✅ 已修复待验`，实际工时 `0.2d`，关联 commit `<hash1>`
  - [ ] B-P2-09 行：`🔄 处理中` → `✅ 已修复待验`，实际工时 `0.3d`，关联 commit `<hash1>`
- [ ] 11.3 docs 回写提交（Commit 2）：
  - 首行：`docs(project-audit-issues): [B-P2-02+B-P2-03+B-P2-09] 回写 fix-p2-frontend-auth-consistency checklist`
  - 记录 hash `<hash2>`

## 任务 12：交付输出
- [ ] 12.1 返回 commit hash pair：`<hash1>` (主代码) + `<hash2>` (docs)
- [ ] 12.2 返回 storage 事件监听代码片段（main.ts）
- [ ] 12.3 返回删除评论后 total-- + emit 代码片段（CommentPanel.vue）
- [ ] 12.4 返回失败项列表（全部通过则 []）

---

**通用跨 AI 断点恢复 10 步自检工作流：**
1. 打开 `openspec/specs/project-audit-issues/spec.md` + `issues-checklist.md`
2. 查 B-P2-02/B-P2-03/B-P2-09 行状态（🔄 / ✅）
3. 打开 `openspec/changes/fix-p2-frontend-auth-consistency/` 四件套
4. 本文件 tasks.md → 找第一条未勾选 `[ ]`
5. 勾选后 `git status` 确认变更范围
6. 勾完后质量门禁：pnpm typecheck + pnpm build
7. 主代码 commit（规范首行）
8. 更新 checklist hash 回写
9. docs commit 提交
10. 结束
