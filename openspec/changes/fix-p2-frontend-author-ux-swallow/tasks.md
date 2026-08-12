# Tasks: fix-p2-frontend-author-ux-swallow

- [x] [B-P2-01] AuthorProfile.vue —— followed 初始化优先用 author.isFollowed
- [x] [B-P2-01] onToggleFollow() 用 API 响应体覆盖 followed.value + 校正 followerCount
- [x] [B-P2-01] onActivated hook 已登录场景二次拉取/校准关注态
- [x] [B-P2-07] file.ts uploadImage() 加 maxSizeMB 默认 5 参数
- [x] [B-P2-07] 增加 jpg/png/gif/webp MIME 白名单校验
- [x] [B-P2-07] file.size 超限时 message.error + Promise.reject，不发网络请求
- [x] [B-P2-08] NavBar.vue fetchProfile.catch 加"静默合法"注释
- [x] [B-P2-08] request.ts doRefresh.catch 加"静默合法"注释
- [x] cd vue-web-ui ; pnpm typecheck
- [x] cd vue-web-ui ; pnpm build
