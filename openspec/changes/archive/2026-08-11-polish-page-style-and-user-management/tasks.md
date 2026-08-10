## 1. 后端：登录锁定落库（spring-cloud-auth）

- [x] 1.1 `LoginRiskServiceImpl` 注入 `AuthUserMapper`；`recordFailure` 达到阈值时同步更新 `system_user` 的 `lock_until = now + LOGIN_LOCK_MINUTES`、`fail_count = 当前计数`
- [x] 1.2 `recordFailure` 每次失败同步更新 `fail_count`（幂等累计）
- [x] 1.3 `clearFailure` 登录成功时同步清空 `system_user` 的 `lock_until`、`fail_count` 归零
- [x] 1.4 落库写操作精确捕获 `DataAccessException` 记 `warn`，不阻断登录流程
- [x] 验收：`mvn clean test -pl spring-cloud-auth`（含 LoginRisk 相关测试）

## 2. 后端：用户管理解锁与 VO（spring-cloud-system）

- [x] 2.1 `UserVO` 补 `lockUntil`、`failCount` 字段（含 `@Schema` 注释）
- [x] 2.2 `UserController` 新增 `PATCH /users/{id}/unlock` 解锁接口（`@SaCheckPermission("system:user:manage")`）
- [x] 2.3 `UserServiceImpl.unlock`：更新 `lock_until=null/fail_count=0`，并用 `StringRedisTemplate` 删除 `auth:login:lock:{username}`、`auth:login:fail:{username}`（system 侧常量注释对齐 `AuthConstants`）
- [x] 验收：`mvn clean test -pl spring-cloud-services/spring-cloud-system`

## 3. 前端：类型与 API 补全（@sca/types、@sca/api）

- [x] 3.1 `packages/types/src/system.ts`：`UserVO` 补 `lockUntil?: string`、`failCount?: number`
- [x] 3.2 `packages/api/src/services/user.ts`：补 `createUser`、`updateUser`、`deleteUser`、`resetPassword`、`unlockUser`
- [x] 3.3 `packages/api/src/services/role.ts`：新增 `listRoles`（GET `/api/system/roles`），并在 `index.ts` 导出
- [x] 验收：`pnpm typecheck`

## 4. 前端：卡片布局（DashboardLayout）

- [x] 4.1 `src/layouts/DashboardLayout.vue`：`main` 内面包屑下方用 `n-card`（`max-w-6xl mx-auto`）统一包裹 `router-view`，内容区尽量填满卡片
- [x] 4.2 `src/router/index.ts`：`buildDashboardChildren` 按 `component` 为 `article/Write`、`article/Drafts` 置 `meta.noCard = true`；布局依据 `route.meta.noCard` 跳过卡片包裹
- [x] 4.3 移除被卡片包裹的 dashboard 页面的 `max-w-* mx-auto` 外壳改为 `w-full`（Profile/Password/MyArticles/Favorites/Likes/MyComments/Follows/History/UserList/Manage/Stats/Monitor；Write/Drafts 为 noCard 例外保留自身宽度）
- [ ] 验收：`pnpm dev` 浏览各页面，卡片样式统一、编辑器保持宽幅（需登录后人工 UI 验证，验证码无法自动化绕过）

## 5. 前端：移除冗余页面标题

- [x] 5.1 移除 dashboard 各页面 `h2.page-title`（Profile/Password/MyArticles/Drafts/Favorites/Likes/MyComments/Follows/History/UserList/Manage/Stats/Monitor）
- [x] 5.2 `Write.vue` 移除大标题（工具栏保留保存/发布按钮）
- [x] 5.3 `MyArticles.vue` 保留「写文章」按钮并置于卡片内合适位置
- [ ] 验收：`pnpm dev` 各页面上方不再显示与菜单名重复的加粗标题（需登录后人工 UI 验证）

## 6. 前端：用户管理表格重构（UserList.vue）

- [x] 6.1 表格列扩展：账号、昵称、头像、邮箱、手机号、个人简介、角色、状态、锁定截止时间、最后登录 IP、最近登录时间、创建时间、操作
- [x] 6.2 状态列覆盖待激活/正常/禁用/锁定并区分展示；锁定截止时间列以 `lock_until` 非空未过期判定「锁定中」，未锁定显示「-」
- [x] 6.3 操作列扩展：「修改 / 重置密码 / 删除 / 解锁 / 踢下线」，解锁仅在锁定中显示
- [x] 6.4 新增/修改共用 `n-modal + n-form` 弹窗（账号/密码/昵称/邮箱/手机号/简介/角色下拉，角色取 `roleApi.listRoles`）；新增重名提示冲突
- [x] 6.5 重置密码弹窗输入新明文密码；删除用 `n-popconfirm` 确认；解锁直接调用并提示
- [x] 6.6 查询表单状态过滤选项调整为 2=正常/3=禁用/4=锁定；新增「新增用户」按钮
- [ ] 验收：`pnpm dev` 完成增删改查、重置密码、解锁全流程验证（需登录后人工 UI 验证）

## 7. 前端：文章列表网格化

- [x] 7.1 `ArticleCard.vue` 增加 `actions` slot（底部操作栏位，默认不渲染），卡片内部 flex 保证同列高度对齐
- [x] 7.2 `MyArticles.vue` 改为 `grid` 网格（1/2/3 列响应式），卡片 = `ArticleCard` + 底部操作栏（状态标签 + 编辑/删除）
- [x] 7.3 `Favorites.vue`、`Likes.vue` 改为与我的文章一致的 `grid` 网格，复用 `ArticleCard` 无操作栏
- [ ] 验收：`pnpm dev` 调整浏览器宽度，三页网格在 1/2/3 列间自动切换、卡片不错位（需登录后人工 UI 验证）