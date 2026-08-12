# Design: fix-p2-frontend-author-ux-swallow

## B-P2-01 关注态刷新不丢失设计

```
AuthorProfile.vue
  - watch(route.params.id) → loadAuthor()
    - loadAuthor() 返回 author
      - 若 author.isFollowed ∈ {true,false} → followed.value = author.isFollowed
      - 否则 → followed.value 保持 false（向后兼容）
  - onToggleFollow()
    - API 成功返回 boolean result
    - ① followed.value = result           （响应直接覆盖，非 !old 反态）
    - ② 本地乐观更新 author.value.followerCount += result ? +1 : -1
    - ③ message.success(...)
  - onActivated()
    - 若 author.value 存在且 isLoggedIn，再调一次 getFollowStatus（或复用 toggle 的同一返回结构）
      让 keep-alive 回来时校准
```

**核心原则**：本地状态以 API 响应为真源，禁止「取反」式猜测。

## B-P2-07 uploadImage 5MB 限制设计

```
uploadImage(file, maxSizeMB = 5)
  1. file.type 白名单校验：
     const ALLOW = ['image/jpeg','image/png','image/gif','image/webp']
     if (!ALLOW.includes(file.type)) → message.error + reject(ERR_INVALID_TYPE)
  2. size 校验：
     const MAX = maxSizeMB * 1024 * 1024
     if (file.size > MAX) → message.error + reject(ERR_FILE_TOO_LARGE)
  3. 通过 → FormData 请求
```

Write.vue 多图 for 循环中：每张图片调用 uploadImage 时都独立走到 ①②，任何一张超限会在那一次 try/catch 被 message.error 提示，不影响其他图（已有结构天然支持）。

## B-P2-08 静默吞修复策略

两类 catch：

### A. 非法静默（需修）

当前 grep `.catch(()` 空体在生产代码有 2 处：
- `NavBar.vue:104` userStore.fetchProfile() —— **合法**（统计展示用，失败 0 兜底）
- `request.ts:171` doRefresh() —— **合法**（failPendingRequestsAndRedirect 已处理）

结论：当前项目生产代码中仅 2 处 catch 空体，**均已在原上下文中附带业务注释说明为何可以静默**，但需**显式**加一行 `// 静默合法：xxxx` 注释以通过 lint 门禁，避免未来新增误判。

### B. 若未来新增批量 API（Promise.all 场景）模板

```ts
Promise.all(ops)
  .catch((err) => {
    console.warn('批量操作失败:', err)
    message.error('部分操作失败，请稍后重试')
    // 若有乐观更新则：likeCount.value = oldLikeCount
  })
```
