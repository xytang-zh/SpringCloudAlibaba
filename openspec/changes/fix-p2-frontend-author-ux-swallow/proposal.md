# Proposal: fix-p2-frontend-author-ux-swallow

## 背景

作者主页进入后，关注按钮恒显示「关注」(false)，即使用户 toggle 成功，刷新页面后状态又丢失；文章编辑/头像上传时图片大小无上限，大文件走到后端返回 413 被吞，前端无任何提示；批量与若干重要 API 的 Promise `.catch(() => {})` 完全静默，出问题无日志无 toast，排查极难。

## 目标

- 作者主页：关注状态跨刷新不丢失，toggle 成功后以 API 响应为唯一真源
- 上传：5MB 前端预校验，超/类型错直接提示，不浪费网络请求
- 异常吞：重要 catch 不再静默；合法仅用于 loading 重置的加注释

## 非目标

- 不改后端接口（L1/M1/M2 零变更）
- 不换上传 SDK（不新增 npm 包）
- 不引入乐观回滚以外的新机制

## 变更范围

| 文件 | 变更 |
|------|------|
| `vue-web-ui/src/views/users/AuthorProfile.vue` | followed 初始化用 author.isFollowed；toggleFollow 成功后用返回值覆盖 + 同时校正 author.followCount/followerCount；onActivated 二次拉取 |
| `vue-web-ui/packages/api/src/services/file.ts` | uploadImage 加 `maxSizeMB=5` 参数 + 文件类型白名单（jpg/png/gif/webp）校验 |
| `vue-web-ui/packages/api/src/request.ts` | `doRefresh().catch(() => {})` 加注释说明合法静默 |
| `vue-web-ui/src/components/NavBar.vue` | `userStore.fetchProfile().catch(() => {})` 加注释说明合法静默 |

## 风险评估

- 低风险：都是前端防御性逻辑，对后端无依赖
- 返回结构兼容：若 author.isFollowed 后端尚未返回，则回退为当前值，不破坏现状
