## 1. 探查前置（已完成）
- [x] 1.1 grep Write.vue：确认无 isDirty / onBeforeRouteLeave / beforeunload（Write.vue:1-102 现状 OK）
- [x] 1.2 grep AuthorProfile.vue：确认 authorId 只在 line 23 取一次、onMounted 只调一次 loadAuthor、无 watch params.id（AuthorProfile.vue:1-113 现状 OK）
- [x] 1.3 grep useInfiniteScroll 定义：确认 reset() / reload() API 是否存在（实施步骤 2 前必查）

## 2. B-P1-03 Write.vue 离开确认修复
- [ ] 2.1 引入 imports：`import { onBeforeRouteLeave, onBeforeUnmount } from 'vue-router'`（若 onBeforeUnmount 已在 vue 中则从 vue 引），实际写时核对 vue / vue-router 各自 export
- [ ] 2.2 新增 `const isDirty = ref(false)`（在 form 之后，submitting 附近）
- [ ] 2.3 `<n-input>` 增加 `@update:value="() => (isDirty = true)"`
- [ ] 2.4 `<MdEditor>` 增加变更事件回调置 isDirty=true（先试 `@update:modelValue`，不行再看组件文档换事件名；兜底可 watch form.contentMd）
- [ ] 2.5 `save()` 函数成功分支中，`message.success` 之后、`router.push` **之前** 加 `isDirty.value = false`
- [ ] 2.6 新增 `onBeforeRouteLeave((to, from) => { if (isDirty.value) return window.confirm('当前文章未保存，离开将丢失内容，确认离开？') })`
- [ ] 2.7 抽出 beforeunload handler：`const handleBeforeUnload = (e: BeforeUnloadEvent) => { if (isDirty.value) { e.preventDefault(); e.returnValue = '未保存确认'; return e.returnValue; } }`
- [ ] 2.8 `onMounted` 内（或其外同级）注册：`onMounted(() => window.addEventListener('beforeunload', handleBeforeUnload))`
- [ ] 2.9 配对注销：`onBeforeUnmount(() => window.removeEventListener('beforeunload', handleBeforeUnload))`

## 3. B-P1-08 AuthorProfile.vue id 切换重载修复
- [ ] 3.1 读 `vue-web-ui/src/hooks/useInfiniteScroll.ts` 确认 composable 返回值：是否有 reset() / clear() / reload() 方法；若无则手动重置
- [ ] 3.2 新增 imports：`import { watch, onBeforeUnmount as _obm } from 'vue'`（实际按需引 watch，其他保留已有）
- [ ] 3.3 替换 `const authorId = route.params.id as string`（删除该固定值，后续直接引用 `String(route.params.id)`）
- [ ] 3.4 新增 `const loadingAuthor = ref(false)`（独立于 useInfiniteScroll 的 loading）
- [ ] 3.5 抽取 `async function loadAuthor(id: string)` 函数：
  - 首行：`const requestId = id; author.value = null; loadingAuthor.value = true;`
  - try 内 `const result = await userApi.getUser(id, { skipErrorHandler: true })`
  - 赋值前守卫：`if (requestId !== String(route.params.id)) return; author.value = result;`
  - catch 块保留原静默降级（`skipErrorHandler` 已开，兼容现有行为）
  - finally 守卫：`if (requestId === String(route.params.id)) loadingAuthor.value = false;`
- [ ] 3.6 替换原 onMounted 逻辑为 `watch(() => route.params.id, (newId) => { if (newId) { const id = String(newId); loadAuthor(id); /* 重置文章列表步骤 3.7 */ } }, { immediate: true, flush: 'pre' })`
- [ ] 3.7 watch 内重置 useInfiniteScroll 文章列表：
  - 若 composable 有 `reset()` → `list.reset()` 或直接调暴露方法
  - 否则手动：`list.value.splice(0, list.value.length); hasMore.value = true;`（注：需查看 composable 内部变量是否可外部直接改——若不可则需要在 composable 加 reset 并同步 commit）
  - 然后触发首页加载（或 composable 自动在 hasMore=true 时触发）
- [ ] 3.8 模板内作者信息卡的 `<n-card>` 外层加 loading 状态：若 `loadingAuthor && !author`，在 author 卡位置展示 `<n-skeleton :rounded="true" :repeat="4" />` 占位（可选；不强制，至少 author=null 时 v-if 不渲染卡，已有该逻辑）

## 4. 红线对齐 + 质量门禁
- [ ] 4.1 红线 1：0 新增 npm 包 → 检查 package.json 无改动
- [ ] 4.2 红线 2：TS strict 0 any → 代码中无 `: any` 声明；若 Write.vue MdEditor 事件回调参数需类型，从 md-editor-v3 import（已在 import 中）
- [ ] 4.3 红线 3：无裸 catch → 检查 AuthorProfile 原 catch {} 与 Write 新代码，所有 catch 要么命名异常变量要么注释说明（注：原 AuthorProfile 空 catch 已按 skipErrorHandler 语义存在，可保留但建议加 `catch (_e)` 显式声明不使用；按用户红线严格要求处理）
- [ ] 4.4 `cd vue-web-ui` 后 `pnpm typecheck` 0 error
- [ ] 4.5 `pnpm build` 成功

## 5. 验收（逻辑层面走查）
- [ ] 5.1 B-P1-03a：撰写页输入标题 1 字 → 点浏览器刷新 → 弹原生确认框（取消不刷新，确认则刷新丢内容）
- [ ] 5.2 B-P1-03b：撰写页输入正文 1 字 → 点顶栏首页 / 搜索等任意外链 → 弹 window.confirm 路由确认
- [ ] 5.3 B-P1-03c：点"保存草稿"成功后 → 点外链不弹 confirm（isDirty=false）
- [ ] 5.4 B-P1-08a：访问 /author/1 → 显示作者 1 的信息与文章 → 浏览器地址栏改 /author/2（或页面上点其他作者链接） → 作者卡换成 2、文章列表换成 2 的（无 1 残留）
- [ ] 5.5 B-P1-08b：在 /author/1 加载中秒切 /author/2 → 最终只显示 2，不会出现 1 响应晚到覆盖 2 的情况

## 6. Git 提交
- [ ] 6.1 主代码 commit：首行 `feat(frontend): [B-P1-03+B-P1-08] 写文章未保存离开确认 + 作者主页 id 切换重加载`，Body 含 `See openspec/specs/project-audit-issues/spec.md#b-p1-03` 与 `#b-p1-08` 锚点
- [ ] 6.2 回写 issues-checklist.md：B-P1-03 行改状态 `🔄 处理中 → ✅ 已修复待验`、实际工时 ~0.4d、认领人 Trae、关联 Change 名 + commit hash；B-P1-08 行改 `🔄 → ✅`、工时 ~0.3d
- [ ] 6.3 checklist 单文件提交：`chore(docs): [B-P1-03+B-P1-08] 回写 issues-checklist 已修复状态 + commit hash`
