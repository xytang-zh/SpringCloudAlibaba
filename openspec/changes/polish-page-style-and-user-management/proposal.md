## Why

个人主页右侧内容当前直接铺在灰色背景上，无卡片容器，页面显得空荡、各页风格不统一；用户管理页信息字段不全（缺邮箱/手机号/头像/简介/锁定截止时间/最后登录 IP）且缺少新增/修改/删除/重置密码等管理操作；我的文章/我的收藏/我的点赞均单列展示，浪费横向空间；页面左上角加粗标题与面包屑菜单名重复冗余。此外，登录锁定状态仅存于 Redis，未回写用户表，管理端无法展示真实的锁定截止时间。

## What Changes

- **卡片化布局**：`DashboardLayout` 右侧内容区以统一卡片包裹（含面包屑），内容尽量填满卡片、整体风格统一；撰写文章/草稿箱编辑器例外，保持宽幅布局。
- **移除冗余标题**：移除 dashboard 内页面左上角与菜单名重复的加粗 `h2` 标题（面包屑已承担导航标识）。
- **用户管理增强**：表格新增邮箱、手机号、头像、个人简介、状态、锁定截止时间、最后登录 IP 列；新增「新增用户 / 修改用户 / 删除用户 / 重置密码 / 解锁」操作。
- **文章列表网格化**：我的文章、我的收藏、我的点赞改为响应式网格（1/2/3 列随浏览器宽度自适应）；我的文章卡片底部提供状态标签 + 编辑/删除操作栏。
- **锁定时间落库**：auth 登录锁定/解锁时同步回写 `system_user.fail_count` / `lock_until`，管理端展示真实锁定截止时间并支持「解锁」操作。

## Capabilities

### New Capabilities

（无新增能力域，全部为既有能力的变化）

### Modified Capabilities

- `home-layout-breadcrumb`: 右侧内容区改为统一卡片包裹并尽量填满卡片；移除与菜单名重复的页面标题。
- `admin-user-table`: 表格字段扩展（邮箱/手机号/头像/简介/锁定截止时间/最后登录 IP）与管理操作增强（新增/修改/删除/重置密码/解锁）。
- `user-auth`: 登录风控锁定/解锁时同步回写用户表锁定字段，保证管理端可读取真实锁定截止时间。
- `user-center`: 我的文章/我的收藏/我的点赞文章列表改为响应式网格展示。

## Impact

- **前端**
  - `vue-web-ui/src/layouts/DashboardLayout.vue` — 卡片包裹布局
  - `vue-web-ui/src/views/system/UserList.vue` — 字段列扩增 + 管理操作
  - `vue-web-ui/src/views/article/MyArticles.vue`、`vue-web-ui/src/views/home/Favorites.vue`、`vue-web-ui/src/views/home/Likes.vue` — 网格化
  - `vue-web-ui/src/components/ArticleCard.vue` — 网格宽度模式适配
  - `vue-web-ui/packages/api/src/services/user.ts` — 补 create/update/delete/resetPassword/unlock
  - `vue-web-ui/packages/types/src/system.ts` — UserVO 补 lockUntil/failCount
- **后端**
  - `spring-cloud-alibaba/spring-cloud-auth/.../service/impl/LoginRiskServiceImpl.java`、`AuthServiceImpl.java` — 锁定/解锁回写用户表
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/.../vo/UserVO.java` — 补 lockUntil/failCount
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/.../controller/UserController.java`、`service/UserServiceImpl.java` — 解锁接口
- **数据库**：`system_user` 表 `lock_until`/`fail_count` 列已存在，无需 DDL 变更。

## Non-goals

- 不调整公开页（Home/Search/Messages/作者主页）的布局与标题。
- 不改变文章详情页样式。
- 不改角色/菜单权限模型与接口权限规则。
- 不做用户批量操作（批量删除/批量导入导出）。