# fix-p1-frontend-k2-write-author-reload

## Why

前端两个 P1 功能缺陷体验阻塞：
1. **B-P1-03**：写文章页（Write.vue）未保存离开页面无任何提示——浏览器刷新、关闭标签、路由切走（点首页/搜索/消息等）3 类场景均直接丢弃已输入的标题/正文内容，作者辛苦写的内容秒没，严重流失风险。
2. **B-P1-08**：作者主页（AuthorProfile.vue）在内部切换 authorId 时（如在 /author/1 页点击某个作者卡片链接跳到 /author/2，或浏览器后退/前进），页面仅渲染旧作者 1 的数据，不会重新加载作者 2 的信息卡 + 文章列表，用户看到的数据与 URL 不一致，产生"点进去怎么还是这个人"的困惑。

两问题同属前端路由/离开事件族，且与 K1（样式卡片）、K3（管理页）视图块无交叉，合并为一个 Change 闭环交付。

## What Changes

### B-P1-03 写文章未保存离开确认

- **isDirty 脏位标志**：Write.vue 新增 `ref(false)`，标题/正文任一输入时置 true，保存成功（草稿/发布）后置 false。
- **路由离开守卫**：`onBeforeRouteLeave(to, from)` 中 `isDirty` 为 true 时弹 `window.confirm('当前文章未保存，离开将丢失内容，确认离开？')`，用户取消则 `return false` 阻止跳转。
- **浏览器刷新/关闭监听**：`onMounted` 注册 `window.addEventListener('beforeunload', handler)`，handler 中 `isDirty` 时调 `e.preventDefault()` 并设置 `e.returnValue = '未保存确认'`（现代浏览器标准写法）；`onBeforeUnmount` 移除监听避免内存泄漏。

### B-P1-08 作者主页 id 切换重新加载

- **watch route.params.id**：用 `watch(() => route.params.id, (newId) => newId && loadAuthor(newId), { immediate: true })` 替代原 `onMounted` 单次调用。
- **竞态防覆盖**：`loadAuthor(id)` 首行记录 `const requestId = id`，`finally` 中若 `requestId !== (route.params.id as string)` 直接丢弃响应（不赋值 author），防止快速切换时旧响应晚到覆盖新数据。
- **loading 状态 + 清空旧数据**：`loadAuthor` 首行 `loading.value = true`，finally 中 `false`；watch 触发时先 `author.value = null` 避免旧数据闪烁。
- **useInfiniteScroll 重置**：authorId 变化时重置无限滚动列表（clear + reload page 1）。

## Capabilities

### Modified Capabilities

- `md-editor-write`: 撰写文章页新增三类离开确认（路由切走/浏览器刷新/标签关闭），脏位正确跟踪标题与正文变更。
- `author-profile`: 作者主页动态路由 id 切换时正确重加载作者卡与文章列表，快速切换无竞态覆盖、无旧数据闪烁。

## Impact

- **仅 2 个 Vue 文件**：`vue-web-ui/src/views/article/Write.vue`、`vue-web-ui/src/views/users/AuthorProfile.vue`。
- **0 新增 npm 包**：仅用 Vue 3 内置 `watch` / `onBeforeRouteLeave` / `onBeforeUnmount` + 标准 `window` API。
- **不涉及后端/DB/ES/其他模块**：纯前端交互修复。

## Non-goals

- 不实现自动保存（autosave）定时器——脏位仅在手动保存成功后清零。
- 不改 AuthorProfile 的关注按钮 followed 刷新丢失问题（归 B-P2-01 单独处理）。
- 不改 Write.vue 的表单校验逻辑（归 B-P1-01 登录校验批次扩展）。
- 不改 useInfiniteScroll composable 内部实现（仅从外部调 reset）。
