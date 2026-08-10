## Context

- `DashboardLayout` 右侧 `main` 现为 `flex-1 min-w-0 overflow-y-auto p-6`，内容直接铺在灰底上；各页面自带 `max-w-4xl/5xl mx-auto`，宽度不统一。
- dashboard 子路由由后端 `system_menu` 动态生成，`meta` 仅有 `title/requiresAuth`，无卡片开关标志。
- 用户管理后端 CRUD 已齐全（`UserController`：page/get/create/update/resetPassword/changeStatus/delete），`system_user` 表已有 `lock_until/fail_count/last_login_ip/email/phone/avatar/bio` 列；后端 `UserVO` 缺 `lockUntil/failCount`。
- 登录风控（`LoginRiskServiceImpl`）仅写 Redis（`auth:login:lock:{username}` / `auth:login:fail:{username}`），未落库；auth 与 system 共享 `system_user` 表（`AuthUser @TableName("system_user")`）与同一 Redis。
- 前端 `@sca/api` 缺角色 API；`GET /api/system/roles` 已存在。

## Goals / Non-Goals

**Goals:**
- 右侧内容以统一卡片承载，风格统一、内容尽量填满；Write/Drafts 编辑器保持宽幅。
- 用户管理表格字段完整、操作齐全（新增/修改/删除/重置密码/解锁/踢下线）。
- 登录锁定状态落库，管理端可展示真实锁定截止时间并支持解锁。
- 我的文章/收藏/点赞改为 1/2/3 列响应式网格。
- 移除 dashboard 内与菜单名重复的加粗标题。

**Non-Goals:**
- 不改公开页（Home/Search/Messages/作者主页）布局与标题。
- 不改文章详情页。
- 不改角色/菜单权限模型。
- 不做批量操作与导入导出。

## Decisions

### D1 卡片采用「布局层统一包裹 + 路由 meta 开关」

`DashboardLayout` 的 `main` 内统一渲染卡片包裹 `router-view`，面包屑留在卡片上方（导航层）：

```
main
├─ BreadcrumbBar（卡片外，导航）
└─ n-card（max-w-6xl mx-auto，卡片承载页面内容）
    └─ <router-view />
```

- 动态路由生成时按 `component` 判断：`article/Write`、`article/Drafts` 置 `meta.noCard = true`，布局据此跳过卡片包裹（编辑器保持宽幅）。
- 页面组件移除自身 `max-w-* mx-auto` 外壳，改为 `w-full`，由卡片决定宽度，避免双层居中。

**替代方案**：每页各自包 `n-card`。否决——风格需逐页维护、易漂移；布局层统一更符合「美观统一」目标。

### D2 锁定状态以「lock_until 非空未过期」为展示依据

管理端「锁定截止时间」列读取 `lock_until`，非空即视为锁定中；状态列仍展示 `status`（1 待激活/2 正常/3 禁用/4 锁定）。锁定判定仍以 auth 的 Redis 为准，`status` 字段不因锁定而改写，避免破坏既有登录校验（`AuthServiceImpl` 仅放行 `status == STATUS_NORMAL`）。

### D3 登录风控落库（auth 侧改造）

`LoginRiskServiceImpl` 注入既有 `SysUserMapper`：

```
recordFailure(username) ──达到阈值──▶ SysUserMapper.updateById
                                        lock_until = now + LOGIN_LOCK_MINUTES
                                        fail_count = count
clearFailure(username)   ───────────▶ SysUserMapper.updateById
                                        lock_until = null
                                        fail_count = 0
```

- 落库失败 `try/catch` 捕获 `DataAccessException` 记 `warn`，不阻断登录（Redis 仍为权威判定）。
- 每次失败也同步 `fail_count`，保证管理端计数可见。

### D4 解锁接口放 system，直接清共享 Redis Key

新增 `PATCH /api/system/users/{id}/unlock`：`UserServiceImpl` 内更新 `lock_until=null/fail_count=0`，并用 `StringRedisTemplate` 删除 `auth:login:lock:{username}`、`auth:login:fail:{username}`（system 侧常量与 `AuthConstants` 对齐，注释来源）。

- **替代方案**：解锁接口放 auth。否决——用户管理域在 system，前端 user API 统一走 system，UI 内聚性更好。
- **代价**：system 依赖 auth 的 Redis Key 命名约定。缓解：常量注释对齐 + 锁本身有 15min TTL 兜底，即使 key 未清也会自动过期。

### D5 用户管理表格扩展（前端 + 后端 VO）

- 后端 `UserVO` 补 `lockUntil`、`failCount`。
- 前端 `UserVO` 补 `lockUntil?: string`、`failCount?: number`；`@sca/api` 补 `createUser/updateUser/deleteUser/resetPassword/unlockUser` 与 `roleApi.listRoles`。
- `UserList.vue` 重构：字段列扩展（账号/昵称/头像/邮箱/手机号/简介/角色/状态/锁定截止/最后登录 IP/最近登录时间/创建时间/操作）；操作列「修改/重置密码/删除/解锁/踢下线」；新增/修改共用 `n-modal + n-form`（角色下拉取 `roleApi.listRoles`）；删除用 `n-popconfirm`；状态过滤选项改为 2/3/4。

### D6 文章列表网格化（复用 ArticleCard + 底部操作栏）

- `ArticleCard` 增加 `actions` slot（底部操作栏位），默认不渲染。
- 三页模板统一为 `grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4`，`items-stretch` 保证同列高度对齐，摘要 `line-clamp-1` 固定行数。
- `MyArticles` 卡片 = `ArticleCard` + 底部操作栏（状态标签 + 编辑/删除）；收藏/点赞直接复用 `ArticleCard` 无操作栏。

### D7 标题移除

- 删除 dashboard 各页面 `h2.page-title`。
- `MyArticles` 保留「写文章」按钮（置于卡片容错区内，与查询/操作区对齐）；`UserList` 新增「新增用户」按钮置于查询表单行。
- `Write` 编辑器移除大标题（工具栏已有保存/发布按钮）。

## Risks / Trade-offs

- [跨服务 Redis Key 耦合（D4）] → 常量注释对齐 + 15min TTL 自动过期兜底；后续可下沉共享常量。
- [auth 落库失败影响登录] → `DataAccessException` 精确捕获记 warn，不阻断；Redis 仍权威。
- [网格卡片高度不齐] → `items-stretch` + 摘要定行数 + 卡片内部 flex 布局。
- [锁定时 `status` 与 `lock_until` 二义] → 展示层仅以 `lock_until` 判定「锁定中」，状态列同时展示 `status`，注释说明。

## Migration Plan

- 无 DDL（`system_user` 列已存在）。
- 后端：system 补 `UserVO` 字段与解锁接口、auth 补落库逻辑，可独立热更新。
- 前端：补类型与 API 方法后重构 `UserList.vue` 与布局，随 dev server 生效。
- 角色下拉依赖 `GET /api/system/roles`，已存在无需后端改动。

## Open Questions

无（关键决策已与需求方确认）。