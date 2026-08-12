# Tasks: Fix P1 Frontend K3 Social (B-P1-04 + B-P1-05 + B-P1-07)

## 任务 1：OpenSpec Change 骨架（四件套）
- [x] 1.1 创建 `openspec/changes/fix-p1-frontend-k3-social/` 目录
- [x] 1.2 创建 `.openspec.yaml`（skip_specs=true + specs=project-audit-issues + 三问题 goal）
- [x] 1.3 创建 `proposal.md`（Why 三问题 + What 变更范围 + 5 章节）
- [x] 1.4 创建 `design.md`（Context 6 调用点 + D1~D5 决策 + 三章验收脚本）
- [x] 1.5 创建 `tasks.md`（本文件）

## 任务 2：issues-checklist.md 状态流转（⏳ → 🔄）
- [ ] 2.1 B-P1-04 行：状态 `⏳` → `🔄 处理中`，认领人 `Trae`，解决版本 `fix-p1-frontend-k3-social`
- [ ] 2.2 B-P1-05 行：状态 `⏳` → `🔄 处理中`，认领人 `Trae`，解决版本 `fix-p1-frontend-k3-social`
- [ ] 2.3 B-P1-07 行：状态 `⏳` → `🔄 处理中`，认领人 `Trae`，解决版本 `fix-p1-frontend-k3-social`

## 任务 3：B-P1-04 修复（Follows.vue）
- [ ] 3.1 imports：`onMounted, ref, watch` → 新增 `computed`，移除 `onMounted`
- [ ] 3.2 新增：`const myId = computed(() => userStore.userInfo?.id)`
- [ ] 3.3 `load()` 函数：
  - [ ] 首行加 `if (!myId.value) { loading.value = false; return }`
  - [ ] `const myId = ... ?? ''` 这行删除（用 computed 值）
- [ ] 3.4 删除 `onMounted(load)`
- [ ] 3.5 新增 `watch(myId, (v) => v && load(), { immediate: true })`
- [ ] 3.6 Tab watch 中 load() 不变（已在 myId 非空时触发）

## 任务 4：B-P1-05 修复（ArticleCard.vue 点赞/收藏）
- [ ] 4.1 新增 CAS 锁 ref：`const isLiking = ref(false)`、`const isFavoriting = ref(false)`
- [ ] 4.2 `onLike()` 重写：
  - [ ] 首行：`if (isLiking.value) return` + `isLiking.value = true`
  - [ ] 缓存旧值：`const old = likeCount.value`
  - [ ] 乐观更新：`likeCount.value = old + 1`
  - [ ] try：`const result = await articleApi.toggleLike(id)` → 若返回对象含 likeCount 则 `likeCount.value = res.likeCount`，否则按 liked=true?+1:-1（对齐响应驱动）
  - [ ] catch：`likeCount.value = Math.max(old, 0)`
  - [ ] finally：`isLiking.value = false`
- [ ] 4.3 `onFavorite()` 同 4.2 模板（favoriteCount / isFavoriting）
- [ ] 4.4 模板点赞按钮加 `:disabled="isLiking"`；收藏按钮加 `:disabled="isFavoriting"`

## 任务 5：B-P1-05 修复（ArticleDetail.vue 点赞/收藏）
- [ ] 5.1 新增 CAS 锁 ref：`const isLiking = ref(false)`、`const isFavoriting = ref(false)`
- [ ] 5.2 `toggleLike()` 重写：
  - [ ] 首行锁判断 + 加锁
  - [ ] 缓存旧状态：`const oldLiked = article.value.liked`、`const oldLikes = article.value.likes`
  - [ ] 乐观更新：`article.value.liked = !oldLiked` + `article.value.likes = oldLikes + (article.value.liked ? 1 : -1)`
  - [ ] try：`const res = await articleApi.toggleLike(id)` → 若 res 为 boolean liked → `article.value.liked = liked`；若 res 含 likes/likeCount 字段 → 直接覆盖计数
  - [ ] catch：`article.value.liked = oldLiked` + `article.value.likes = Math.max(oldLikes, 0)`
  - [ ] finally：解锁
- [ ] 5.3 `toggleFavorite()` 同 5.2 模板（favorited / favorites / isFavoriting）
- [ ] 5.4 模板两按钮加 `:disabled`

## 任务 6：B-P1-05 修复（CommentPanel.vue toggleLike）
- [ ] 6.1 保留 `liking[]` 机制（评论级），仅修改回滚逻辑
- [ ] 6.2 `toggleLike()` 中 catch 块：
  - [ ] `comment.likeCount = Math.max(prev.likeCount, 0)`（兜底负数）
- [ ] 6.3 try 块成功后：若 `toggleCommentLike` 返回对象含 likeCount 字段 → `comment.likeCount = res.likeCount`

## 任务 7：B-P1-07 修复（Monitor.vue + useWebSocket.ts）
- [ ] 7.1 Monitor.vue imports：新增 `import { getToken } from '@sca/utils'`、`import { useUserStore } from '@/store/user'`（若未引入）
- [ ] 7.2 useWebSocket 调用前：
  - [ ] `const userStore = useUserStore()`（若未实例化）
  - [ ] `const rawToken = userStore.token || getToken()`（双源兜底）
- [ ] 7.3 URL 改：`ws://host/ws/monitor` → `ws://host/ws/monitor?token=${encodeURIComponent(rawToken)}`
- [ ] 7.4 useWebSocket.ts 增强：
  - [ ] 新增变量：`let retryAttempts = 0`
  - [ ] `onopen` 回调加：`retryAttempts = 0`
  - [ ] `scheduleReconnect()` 改为：
    - [ ] `retryAttempts += 1`
    - [ ] `const backoff = Math.min(1000 * Math.pow(2, retryAttempts), 8000)`
    - [ ] `setTimeout(connect, backoff)`

## 任务 8：静态断言（三章验收第一章）
- [ ] 8.1 B-P1-04 三断言（watch myId / load return / 无 onMounted load）
- [ ] 8.2 B-P1-05 断言（CAS 锁定义 ×5 / Math.max ×5 / disabled 绑定）
- [ ] 8.3 B-P1-07 断言（token query encodeURIComponent / 2**retryAttempts 指数退避）

## 任务 9：前端质量门禁
- [ ] 9.1 `cd vue-web-ui ; pnpm typecheck` → 0 error
- [ ] 9.2 `cd vue-web-ui ; pnpm build` → exit 0，无 warning 红线

## 任务 10：Git 双提交规范
- [ ] 10.1 主代码 commit：
  - 首行：`feat(frontend): [B-P1-04+B-P1-05+B-P1-07] 关注页空串防错 + 点赞收藏 CAS 回滚不负数 + 监控 WS 带 Token`
  - Body：`See openspec/specs/project-audit-issues/spec.md#b-p1-04 #b-p1-05 #b-p1-07`
  - 记录 commit hash：COMMIT_A
- [ ] 10.2 issues-checklist.md 回写：
  - B-P1-04：状态 `🔄` → `✅ 已修复待验`，实际工时 `~0.2d`，关联 commit `COMMIT_A`
  - B-P1-05：状态 `🔄` → `✅ 已修复待验`，实际工时 `~0.5d`，关联 commit `COMMIT_A`
  - B-P1-07：状态 `🔄` → `✅ 已修复待验`，实际工时 `~0.3d`，关联 commit `COMMIT_A`
  - 三行「解决版本」列均 = `fix-p1-frontend-k3-social`
- [ ] 10.3 docs 回写提交：
  - 首行：`docs(project-audit-issues): [B-P1-04+B-P1-05+B-P1-07] 回写 fix-p1-frontend-k3-social checklist`
  - 记录 commit hash：COMMIT_B

---

## 最终交付（10 步闭环输出）
- [ ] Commit hash pair：`{ main: COMMIT_A, docs: COMMIT_B }`
- [ ] CAS 回滚实现片段（ArticleCard onLike）
- [ ] WS 建立连接代码片段（Monitor.vue useWebSocket call）
- [ ] 失败项清单（无 = 空列表）
