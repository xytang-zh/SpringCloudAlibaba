## Why

基准提交 2bd0d94 后，系统存在两项 P0 级安全风险需当日闭环：
1. **[C-P0-04] 后端管理接口越权漏洞**：RoleController（5 个接口）、MenuController（tree/create/update/delete 4 个接口 + myMenus 绕过 Sa-Token 信任 Header）、AuthController.kickout（踢任意用户下线接口）总计 **10 个写/敏感接口全部缺失 `@SaCheckPermission` 权限注解**。任何普通登录用户（非管理员）携带有效 JWT 即可：
   - 查询/新增/修改/删除角色 → 给自己授超级管理员权限
   - 查询/新增/修改/删除菜单 → 篡改导航或篡改权限标识
   - 构造 header `X-Login-Id: 1` → 读到超级管理员菜单树
   - 踢任意 ID 用户下线 → 登录态 DoS 攻击
   对比已合规的 UserController（全接口加了 `@SaCheckPermission("system:user:manage")`），以上 3 个 Controller 属典型缺失。
2. **[B-P0-04] 用户管理删除 NPopconfirm 易误删 + 高风险操作无确认**：
   - 删除按钮虽然加了 NPopconfirm，但对「删除超级管理员」这一特殊操作未禁用 / 未强制输入用户名确认
   - 「踢下线」「重置密码」「解锁」等管理操作**完全缺失二次确认弹窗**，手滑即可触发不可逆/破坏性动作
   - 重置密码与解锁操作在 UserController 中已存在，前端却尚未将其入口挂到操作列（之前排查时 handleUnlock/kick 函数已写好但没在操作列呈现），操作入口与权限不对齐

## What Changes

### C-P0-04 后端管理接口权限注解补齐

- **RoleController**（5 接口）：每个写/读接口方法上统一加 `@SaCheckPermission("system:role:manage")`
- **MenuController**（5 接口 + 1 敏感读）：
  - tree/create/update/delete → `@SaCheckPermission("system:menu:manage")`
  - myMenus：**不再信任 Header X-Login-Id**，改用 `cn.dev33.satoken.stp.StpUtil.getLoginIdAsLong()` 取当前登录用户；未登录走 `AuthException(AUTH_TOKEN_MISSING)` 原逻辑不变
- **AuthController.kickout**（1 接口）：`POST /kickout` 加 `@SaCheckPermission("system:user:manage")`
- 权限标识命名对齐既有 `system:user:manage`、`system:role:manage`、`system:menu:manage` 三段式规范，与数据库 `system_menu.perms` 字段存储保持一致

### B-P0-04 用户管理危险操作二次确认对齐

- **删除用户 Popconfirm 强化**：如目标用户 `roleCode == 'super_admin'` → 删除按钮 `disabled`，且 Popconfirm 显示「超级管理员不可删除，请先降级角色」；否则仍保留确认，并将按钮文案改为「删除（永久）」
- **踢下线、重置密码、解锁三个入口新增 Popconfirm**：每个危险动作单独挂 NPopconfirm，确认文案明确标识不可回退性；三个入口和「修改」一起呈现在操作列，解锁仅在锁定态显示
- **所有删除/写操作按钮统一添加 loading 状态**：避免双击重复发送 HTTP 请求（当前 handleDelete/handleUnlock/kick 都缺 `{ loading: true }` 防止连击）

## Capabilities

### Modified Capabilities

- `admin-user-table`（系统管理 - 用户表）：操作列完整展示修改 / 重置密码 / 删除 / 解锁 / 踢下线 5 个入口，每个危险入口具备二次确认；删除超管禁用；危险动作防双击 loading
- `stp-permission`（系统权限）：Role / Menu / Auth kickout 接口统一纳入 Sa-Token 注解校验，按 `system:*:manage` 三段式权限标识匹配；`/menus/my` 不再信任 Header 透传，登录态只信 StpUtil
- `user-auth`（认证中心）：`POST /kickout` 接口需 `system:user:manage` 权限才可调用

## Impact

### 后端（Java 源文件 3 个）

| 文件 | 变更点 |
|------|--------|
| `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/.../controller/RoleController.java` | 5 个接口加 `@SaCheckPermission("system:role:manage")`，引入 `cn.dev33.satoken.annotation.SaCheckPermission` |
| `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/.../controller/MenuController.java` | ① tree/create/update/delete 加 `@SaCheckPermission("system:menu:manage")`；② myMenus 方法改为 `StpUtil.getLoginIdAsLong()` 获取 loginId，不再读 Header；删 unused import `HttpServletRequest` / `HeaderConstants` |
| `spring-cloud-alibaba/spring-cloud-auth/.../controller/AuthController.java` | kickout 方法加 `@SaCheckPermission("system:user:manage")`，引入 `SaCheckPermission` import |

### 前端（Vue 源文件 1 个，@sca/api & types 已对齐）

| 文件 | 变更点 |
|------|--------|
| `vue-web-ui/src/views/system/UserList.vue` | ① 操作列补重置密码 / 解锁 / 踢下线 3 个入口，挂到 btn 数组中；② 3 个新入口 + 删除 4 个都包 NPopconfirm；③ 删除超管 disabled + 文案提示；④ 四个 handleXxx 函数统一切入 `loading.value = userId` 粒度的防连击 loading |

### 数据库 / 配置

- 无 DDL 变更；无 Nacos / application.yml 变更
- 前提：数据库 `system_menu` 已存在 `system:role:manage` 与 `system:menu:manage` 两条菜单权限标识（如未插入，后端启动后仍可由 `StpInterfaceImpl` 的 DB 查询驱动：若管理员已在 UserController 接口成功操作，则该用户已持 `system:user:manage`，通过 SQL 在 `sys_user_role → sys_role_menu → perms` 链获得）

## Non-goals

- **不新增 RoleList / MenuList 前端管理页**（仅后端接口权限硬化；前端页面属后续 P1 项）
- **不修改 UserController 的权限规则**（已对齐 `system:user:manage`，本次不改）
- **不调整 Sa-Token 的 StpInterface 查询 SQL / 缓存**（属 C-P0-02 Change B 覆盖范围，本次不越界）
- **不实现「强制输入用户名确认删除」极端保护**（P2 优化，当前 Popconfirm + 禁用超管删除已满足 P0）
