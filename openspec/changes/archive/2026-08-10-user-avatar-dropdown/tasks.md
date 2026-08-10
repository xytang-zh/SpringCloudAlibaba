## 1. 后端：获赞数统计

- [x] 1.1 `spring-cloud-blog/.../vo/UserVO.java` 新增 `likeCount` 字段（`@Schema(description = "获赞数（所有文章被点赞总数）")`，类型 `Long`，可空）
- [x] 1.2 `spring-cloud-blog/.../mapper/ArticleMapper.java` 新增 `selectLikeCountSum(authorId)` 聚合方法：`SELECT COALESCE(SUM(likes), 0) FROM blog_article WHERE author_id = ? AND deleted = 0`（用 `@Select` 注解，避免新增 XML）
- [x] 1.3 `spring-cloud-blog/.../service/impl/FollowServiceImpl.java` 的 `getProfile()` 填充 `likeCount`（调 `articleMapper.selectLikeCountSum`），`followers/following` 列表不统计（保持 `toVO` 只算关注/粉丝）
- [x] 1.4 验证：`mvn -pl spring-cloud-services/spring-cloud-blog -am checkstyle:check` 通过；启动服务后 `GET /api/blog/users/me/mine` 返回体含 `likeCount`

## 2. 前端：类型、Store 与资料数据

- [x] 2.1 `vue-web-ui/packages/types/src/system.ts` 的 `UserVO` 新增 `likeCount?: number`（注意：统计数字非 ID，用 number）
- [x] 2.2 `vue-web-ui/src/store/user.ts` 新增 state `profile: UserVO | null` 与 action `fetchProfile()`（调 `@sca/api` 的 `getMyProfile`），`reset()` 中清空 `profile`
- [x] 2.3 验证：`pnpm typecheck`（在 `vue-web-ui/` 下执行）通过

## 3. 前端：路由目标常量与命名规整

- [x] 3.1 新建 `vue-web-ui/src/constants/routes.ts`：导出 `ROUTE` 常量（`HOME: '/'`、`HOME_CENTER: '/home'`、`PROFILE: '/home/profile'`、`FOLLOWS: '/home/follows'`、`FAVORITES: '/home/favorites'`、`LOGIN: '/login'`），带「与后端菜单 path 对齐」的注释
- [x] 3.2 `vue-web-ui/src/router/index.ts` 的 `toRouteName` 由 `Home-{seg}` 规整为 PascalCase 层级名（`Home-profile` → `HomeProfile`），保证动态路由 name 唯一且可读
- [x] 3.3 验证：`pnpm typecheck` 通过；控制台 `router.hasRoute('HomeProfile')` 为 true（hasRoute 真值在浏览器验证阶段 4.4 确认）

## 4. 前端：NavBar 头像悬浮下拉

- [x] 4.1 `vue-web-ui/src/components/NavBar.vue` 改造：用 `n-dropdown`（`trigger="hover"`）包裹头像，用 `type:'render'` 信息卡片（头像 + 昵称 + 粉丝/关注/获赞三列，缺失以 0 兜底），`options` 渲染「我的主页/我的关注/我的收藏/退出」四项
- [x] 4.2 头像本身 `@click` 跳 `router.push(ROUTE.HOME_CENTER)`；菜单 `@select` 按 key 分发：`profile → ROUTE.PROFILE`、`follows → ROUTE.FOLLOWS`、`favorites → ROUTE.FAVORITES`、`logout → userStore.logout() + router.push(ROUTE.HOME)`
- [x] 4.3 挂载时若已登录调 `userStore.fetchProfile()`（失败静默，统计以 0 兜底）；未登录侧保持「登录」按钮不变
- [x] 4.4 验证：playwright 浏览器验证通过——悬浮头像展开个人信息卡片与四菜单、点击头像直达 `/home/profile`、「我的关注」跳 `/home/follows`、「退出」回首页并恢复登录按钮；另修复守卫兜底 redirect 抢先导致 `/home` 动态路由首次无法注册的既有缺陷

## 5. 文档同步与规格落地

- [x] 5.1 手动同步 delta 到主 specs：新建 `openspec/specs/user-avatar-dropdown/spec.md`；合并 `openspec/specs/user-center/spec.md`（个人主页需求加获赞数 + 新增「我的资料统计」需求）
- [x] 5.2 验证：`openspec validate` 通过；`个人博客项目需求文档.md` 无「顶栏头像下拉」相关冲突描述（仅 avatar_url 字段，无需更新）