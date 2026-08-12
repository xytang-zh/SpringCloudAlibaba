## Context

见 proposal.md — Why。现状关键点：

### Write.vue（撰写页）
- `form.title` 用 `n-input v-model:value` 双向绑定；`form.contentMd` 用 `MdEditor v-model` 双向绑定。
- `save(status)` 函数在 `submitting=false` 时调用 API，成功后 `router.push()` 跳列表页。
- 当前**无**任何离开拦截：路由跳转（含 `router.push` 成功后自跳、用户点导航）、浏览器 F5/刷新、关闭标签——内容直接丢失。
- 编辑态（`editId` 存在）加载回填后，用户若删改标题正文又跳走，同样丢失变更。

### AuthorProfile.vue（作者主页）
- 路由：`/author/:id`（params.id 是字符串）。
- `useInfiniteScroll<ArticleVO>((page, size) => articleApi.pageArticles({ page, size, sort: 'time', authorIds: authorId }))` — 此 composable 的 `authorIds` 在初始化时被闭包捕获 `authorId = route.params.id`，后续 route.params.id 变化**不会**让 pageArticles 请求的 authorId 变，仍查旧作者。
- `onMounted` 仅调一次 `userApi.getUser(authorId, { skipErrorHandler: true })`，id 切换不会重调。
- 无竞态保护：若用户先访问 /author/1 再秒切 /author/2，而 1 的 getUser 响应晚于 2，则 author.value 被 1 覆盖，显示与 URL 不一致。

## Goals / Non-Goals

**Goals:**
1. Write.vue 脏位正确跟踪 title/contentMd 变更，保存成功后清零。
2. Write.vue 路由切走（非自身 save 成功 push 路径）未保存时弹 confirm。
3. Write.vue 浏览器刷新/关闭标签未保存时弹浏览器原生确认框（beforeunload）。
4. AuthorProfile watch route.params.id，变化时重新加载 author 信息与文章列表（含 useInfiniteScroll 重置）。
5. AuthorProfile 快速切换 id 时旧响应不覆盖新数据（竞态保护）。
6. 切换 id 时先清 author.value 避免旧数据闪烁，loading 状态正确。

**Non-Goals:**
- 不实现 autosave 定时器。
- 不改 B-P2-01（followed 刷新丢失）。
- 不改 useInfiniteScroll composable 源码（仅外部调 reset/reload）。

## Decisions

### 1. Write.vue 脏位 isDirty 管理

- **方案**：
  - `const isDirty = ref(false)`
  - `<n-input>` 用 `@update:value` 额外设 `isDirty = true`（v-model 已绑定，但 update 事件额外触发脏位）
  - `<MdEditor>` 用 `@on-change`（或 `@update:modelValue`）设 `isDirty = true`
  - `save()` 成功分支（`message.success` 后）设 `isDirty = false`
- **理由**：v-model 同步更新 form，但脏位是"用户是否改过且未保存"的独立状态，必须与 form 值解耦——保存成功后不管 form 值是什么，脏位都清零；编辑态回填时 form 变了但脏位保持 false（是系统加载的，不算用户改）。
- **替代**：watch form.title + form.contentMd → 缺点是编辑态回填也会触发脏位，需要额外的 `skipNext` flag，反而复杂；否决。

### 2. Write.vue 路由离开 vs 自跳区分

- **方案**：`onBeforeRouteLeave()` 中不区分 to 路径，只要 `isDirty === true` 一律 `window.confirm`；`save()` 成功后先手动设 `isDirty = false` 再 `router.push`，此时守卫不会弹。
- **理由**：`router.push` 是同步设置 isDirty=false 后才触发守卫，时序正确；不需要加 flag 标记"合法离开"，代码最简洁。
- **替代**：to.params 等判断 → 没必要，统一 confirm 最清晰。

### 3. Write.vue beforeunload 监听注册/注销

- **方案**：
  - 抽出 handler：`const handleBeforeUnload = (e: BeforeUnloadEvent) => { ... }`
  - `onMounted(() => window.addEventListener('beforeunload', handleBeforeUnload))`
  - `onBeforeUnmount(() => window.removeEventListener('beforeunload', handleBeforeUnload))`
- **理由**：严格配对避免内存泄漏（SPA 路由切换组件反复挂载/卸载场景）。
- **浏览器兼容性**：现代浏览器（Chrome/Edge/Firefox/Safari）标准写法是 `e.preventDefault()` + `e.returnValue = '任意字符串'`，用户看到的是浏览器通用文本（无法自定义），这是规范限制，接受。

### 4. AuthorProfile watch params.id + immediate:true 替代 onMounted

- **方案**：
  - 删掉原来的 `const authorId = route.params.id as string` 固定值，改为直接引用 `route.params.id`
  - `watch(() => route.params.id, (newId) => { if (newId) loadAuthor(String(newId)) }, { immediate: true, flush: 'pre' })`
  - `loadAuthor(id: string)` 内部首行：`const requestId = id; author.value = null; loadingAuthor.value = true;`（新增 loadingAuthor 独立 ref，不与 useInfiniteScroll 的 loading 混用，避免文章列表 loading 与作者卡 loading 互相干扰）
- **理由**：`immediate:true` 让首次挂载与后续 id 切换走同一条路径，消除 `onMounted` 与 `watch` 两份重复逻辑；flush:'pre' 保证在 DOM 更新前先清旧数据，避免闪烁。

### 5. AuthorProfile 竞态保护（requestId 版本号）

- **方案**：`loadAuthor(id)` 中，异步 await `userApi.getUser(id)` 之后、赋值 `author.value = result` **之前**，判断：`if (requestId !== String(route.params.id)) return;` 直接丢弃；finally 块同样先判断再设 `loadingAuthor.value = false`。
- **理由**：最小侵入的竞态防护——不需要 AbortController（虽然也可以，但 userApi 封装层未必支持 signal，版本号判断更通用）。
- **替代**：`lastRequestId = ref(0)` 递增序号 → 效果等价，但字符串 id 直接比较更直观，省一个 number。

### 6. AuthorProfile useInfiniteScroll 重置

- **方案**：watch route.params.id 时，除了 `loadAuthor(newId)`，还需要重置文章列表。先查看 `useInfiniteScroll` composable 是否暴露 `reset()` 方法；若无，则：
  - 方案 A：手动 `list.value = []; hasMore.value = true;` 再手动调 loadPage(1)
  - 方案 B：给 useInfiniteScroll 加个 `key`（用 route.params.id 当 key）让 Vue 重新创建整个 composable → 缺点会触发 DOM 重建，列表闪烁重；否决，优先 A。
- **探查前置**：实施时先 grep useInfiniteScroll 定义，确认 API。

## Risks / Trade-offs

- [B-P1-03 window.confirm Naive UI 风格不一致] → 路由离开用浏览器原生 confirm 而非 n-dialog 的原因：`onBeforeRouteLeave` 必须同步返回 boolean/false，n-dialog 是异步 Promise，无法阻塞守卫；接受原生弹窗视觉差异。
- [B-P1-03 MdEditor 事件名差异] → md-editor-v3 的 modelValue 变更事件名需核对文档（v6 通常是 `@on-change` 或 `@update:modelValue`），实施时以实际触发为准；最坏情况 watch form.contentMd 兜底。
- [B-P1-08 useInfiniteScroll 无 reset 方法] → 若 composable 未暴露重置 API，手动按方案 A 清理 list/hasMore + 触发首页加载；接受少量重复代码。
- [B-P1-08 loadingAuthor 新增 ref 与 useInfiniteScroll.loading 并列] → 两处 loading 独立是刻意设计：作者卡加载慢 vs 文章列表加载慢可分别展示；不追求合并为单一 loading（否则某一侧慢会让整页都转圈圈）。

## Open Questions

- 无。两处修复的关键歧义（离开确认时机、竞态策略）已在 decisions 中明确。
