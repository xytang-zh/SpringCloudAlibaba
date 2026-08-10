## Context

现状（详见 `proposal.md`）：超级管理员凭据存于 Nacos、登录走"不查库"特殊通道，`sys_menu`/`sys_role_menu` 表为空，前端菜单硬编码在 `constants/menu.ts`。本次改造让超管与菜单全部由数据库驱动，登录与权限判定链路随之重构。

关键约束：
- 业务表由各服务 Flyway 在启动时创建，MySQL 容器 `initdb` 阶段业务表尚不存在，故默认数据必须走 Flyway。
- 登录在 `spring-cloud-auth`，system 服务不持有用户密码，只提供角色/菜单数据。
- 后端禁止在 Service 直接操作 `HttpServletRequest`，`X-Login-Id` 需在 Controller 读取后传入 Service。
- 雪花 ID 在前端序列化为 String，菜单/用户 ID 前端一律 `string` 接收。

## Goals / Non-Goals

**Goals:**
- 超管凭据迁入 `sys_user`，登录、权限、菜单全部以数据库为单一事实源。
- 菜单按 `menu_scope`（首页/主页）区分，按用户角色查询并组装树。
- 前端个人主页路由依据菜单树动态注册，删除硬编码菜单数据。

**Non-Goals:**
- 不做菜单在线管理页面（增删改），菜单维护先靠 Flyway SQL。
- 不改认证风控/验证码/SSO/OAuth2，仅拆除超管特殊分支。
- 不迁移博客演示数据（`seed.sql` 保持手动）。

## Decisions

### 决策 1：`sys_menu` 新增 `menu_scope` 字段区分作用域

新增列 `menu_scope SMALLINT NOT NULL DEFAULT 2`：`1`=首页公开菜单（游客可见，不参与角色分配），`2`=个人主页菜单（登录后按角色可见）。

- 备选：用 `menu_type` 区分作用域 —— 不可行，`menu_type` 已表达"目录/菜单/按钮"。
- 备选：按 path 前缀推断 —— 脆弱，无法表达"游客可见"这一权限语义。
- 结论：独立作用域字段最清晰，未来扩展管理端菜单只需加取值 `3`。

### 决策 2：菜单树结构 = 目录分组 + 菜单叶子

`menu_type=1` 的**目录**作为分组节点，`menu_type=2` 的**菜单**作为叶子；首页菜单为平铺叶子（`parent_id=0`）。树组装在 system 服务完成，返回 `MenuTreeNode`（含 `id/parentId/name/type/path/component/icon/children`）。

```
个人主页菜单树（menu_scope=2）
├── 基础(目录 2001)
│   ├── 个人资料(2101) /dashboard/profile
│   └── 修改密码(2102) /dashboard/password
├── 内容管理(目录 2002)
│   ├── 我的文章(2103) /dashboard/articles
│   └── ... 共 10 个叶子
├── 系统管理(目录 2003)   ← 仅 super_admin/ADMIN
└── 运维(目录 2004)       ← 仅 super_admin/ADMIN
```

### 决策 3：两个查询接口，分离公开与登录态

- `GET /api/system/menus/public`：查 `menu_scope=1` 且 `visible=1` 的菜单组装树，**无需登录**。
- `GET /api/system/menus/my`：Controller 读 `X-Login-Id` → 用户 → `sys_user_role` → `sys_role` → `sys_role_menu` → `sys_menu(scope=2)` → 组装树；无 `X-Login-Id` 抛未登录异常。

- 备选：单一接口带 `scope` 参数 —— 游客与登录态语义混杂，且 `my` 必须鉴权，分开更符合 RESTful 职责。
- 备选：菜单树由前端组装 —— 前端需要多次请求且暴露关系，交给后端一次返回更简单。
- 结论：两接口分离。`my` 结果可按用户缓存 Redis（TTL 30min ±10%），首次实现先直查，缓存留待需要时再加（菜单数据量小）。

### 决策 4：超管判定从"固定 ID=0"改为"角色含 super_admin"

`StpInterfaceImpl` 删除 `isSuperAdmin(loginId == 0)` 分支，全部用户统一走 Dubbo 查询。`getRoleList` 直接返回角色码；`getPermissionList` 先取角色，若含 `super_admin` 返回 `*:*:*`，否则返回角色关联菜单的按钮 perms。

- 备选：把 root 用户 `id` 设为保留值 0 —— 雪花 ID 恒为正大数（0 不与业务冲突），但"影子 ID"与数据库驱动理念相悖，且 admin 等真实用户也存在，判定逻辑混乱。
- 结论：角色判定是 RBAC 的自然表达，且与 `@SaCheckRole("super_admin")` 语义一致。
- 代价：`getPermissionList` 需先查角色再查权限，多一次缓存/DB 读取；权限结果已缓存，可接受。

### 决策 5：Flyway `V1.5.0__init_rbac_menu_data.sql` 承载全部基础数据

system 服务当前最高版本 `V1.2.0`（且已有未执行的 V1.3.0 monitor / V1.4.0 message-chat），新增 `V1.5.0`，幂等（`ON DUPLICATE KEY UPDATE` / 条件 DELETE）：

1. `ALTER TABLE sys_menu ADD COLUMN menu_scope ...`。
2. 插入 `root` 用户（`id=9001`，密码 `Abcd1234` 的 Argon2id 哈希）并关联 `super_admin` 角色。
3. `admin`（id=1）降级：删除其 `super_admin` 关联，插入 `ADMIN` 角色（<span>id=4</span>，Flyway 原只建 super_admin/USER/AUTHOR）并关联。
4. 插入全部菜单数据（公开 5 项 + 个人主页 4 目录 + 17 叶子 + 8 按钮权限点）与 `sys_role_menu` 分配。

菜单 ID 按区间规划便于阅读（学习项目明文 ID）：公开 `1001-1005`，主页目录 `2001-2004`，主页叶子 `2101-2117`，按钮权限点 `3001-3008`。

### 决策 6：角色-菜单分配明细

| 角色 | id | 可见主页菜单 |
|------|----|------------|
| super_admin | 1 | 全部（基础+内容管理+系统管理+运维） |
| ADMIN | 4 | 全部 |
| USER | 2 | 基础 + 内容管理 |
| AUTHOR | 3 | 基础 + 内容管理 |

首页公开菜单（scope=1）不写入 `sys_role_menu`，由 `public` 接口直接查询。分配时**目录节点与叶子节点都分配**，保证树组装时父节点完整。

### 决策 7：前端改造

- `constants/menu.ts`：删除 `PUBLIC_MENUS`/`PERSONAL_MENUS` 数据，保留类型定义与图标 key 约定。
- `packages/api`：新增 `fetchPublicMenus()`、`fetchMyMenus()`。
- `store/user.ts`：登录/进入 dashboard 时拉 `myMenus`，存 Pinia；据此生成 `RouteRecordRaw[]`（懒加载 `() => import('@/views/' + component)`）。
- `router/index.ts`：公开路由、登录页保持静态；`/dashboard` 改为动态：守卫中若动态路由未注册，先拉菜单 → `addRoute` 注入 → 重新导航；未分配菜单访问重定向到 `/dashboard/profile`。
- `SideMenu.vue`：适配接口树结构（目录→group、菜单→item），图标经 `iconMap` 转换。
- `public` 菜单：`PublicLayout` 从 `fetchPublicMenus()` 拉取渲染（游客可拿）。

```
登录 → store 拉 /menus/my → 生成动态路由 addRoute → 进入 /dashboard → SideMenu 渲染菜单树
游客 → PublicLayout 拉 /menus/public → 渲染公开左侧菜单
```

## Risks / Trade-offs

- **root 密码哈希预置**：`Abcd1234` 的 Argon2id 哈希需在编写迁移 SQL 时生成 → 用后端 `PasswordEncoder`（Bouncy Castle）生成后写入，与 `seed.sql` 同参数（m=16384,t=3,p=2）。
- **动态路由未注册时访问越权**：守卫需在进入 `/dashboard` 前确保拉取并注入动态路由，否则直接输 URL 会命中兜底 404 → 守卫先 `await ensureDynamicRoutes()` 再放行。
- **权限缓存陈旧**：菜单分配变更后，已缓存角色/权限 30 分钟内不刷新 → 变更后重新登录或等待 TTL，可接受（学习项目）。
- **旧库升级**：已有环境 `admin` 已关联 `super_admin`，V1.5.0 需先删除该关联再降级 → 迁移脚本内条件 DELETE + INSERT，幂等。
- **`getPermissionList` 多一次角色查询**：权限点依赖角色判定 → 角色结果已缓存，性能影响可忽略。

## Migration Plan

1. 后端代码：`StpInterfaceImpl` 判定重构 → `AuthServiceImpl` 删超管分支 → 删 `SuperAdminProperties` → 新增菜单查询接口 → 更新 `AuthServiceImplTest`/`StpInterfaceImplTest`。
2. 数据：编写 `V1.5.0__init_rbac_menu_data.sql`（含 root 哈希、菜单、角色分配、admin 降级）。
3. 配置：删除 `script/sql/mysql/03-nacos-config.sql` 中 `security.super-admin` 段，重放 SQL 同步 Nacos。
4. 前端：类型与 `packages/api` → `store/user.ts` → `router/index.ts` → `SideMenu`/`DashboardLayout`/`PublicLayout` → 删除硬编码数据。
5. 验证：清卷重建或已有库执行迁移；`root/Abcd1234` 登录验证全菜单与超管权限；`admin/Admin@123` 验证 ADMIN 菜单；`alice01` 验证 USER 菜单；游客验证首页菜单与公开页。

## Open Questions

- 菜单发生时，前端 `PUBLIC_MENUS` 中"首页/订阅/关注/收藏/历史"的粗粒度与后端 `sys_menu` 一一对应，无需额外映射。无待决未知项。