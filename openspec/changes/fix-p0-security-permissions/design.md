## Context

1. **权限注解基线**：UserController 已正确使用 `cn.dev33.satoken.annotation.SaCheckPermission("system:user:manage")`，StpInterfaceImpl 通过「角色 → 菜单 perms」SQL 关联给管理员角色返回该权限，说明 `Sa-Token → Spring MVC 拦截器 → 注解校验 → 异常处理` 链路正常。
2. **项目红线（已固化）**：禁止 `@Autowired` 字段注入（本 Change 不涉及注入）、禁止 `throw new RuntimeException`（使用 BizException/AuthException 已有业务异常）、禁止 `catch(Exception|Throwable)`（本次 MenuController myMenus 不捕获异常，由 GlobalExceptionHandler 统一处理）。
3. **`/menus/my` 历史背景**：原实现直接信任 Header `X-Login-Id`（网关 SaAuthWebFilter 透传），但该 Header **可被伪造**——若反向代理配置疏漏，恶意客户端可直接构造 Header 读别人菜单。由 Sa-Token Cookie/Header 原生 `StpUtil.getLoginId()` 取到的 loginId 经签名校验，才是可信来源。
4. **Auth `POST /kickout` 与 System `POST /users/{id}/kickout`**：两者功能重叠。本 Change 先给 **Auth 的 kickout 加注解**；System 的 kickout 在 UserController 已加（Line 169），无需重复。
5. **前端 UserList 状态**：`vue-web-ui/src/views/system/UserList.vue` 已实现：
   - `handleDelete(user)`、`handleUnlock(user)`、`kick(user)` 三个操作函数已写好 → 调 API + message.success + load()
   - API 层：`userApi.deleteUser/unlockUser/kickOffline` 已存在（@sca/api/services/user.ts）
   - 但操作列 render 函数仅展示「修改 / 重置密码 / 删除」3 个；解锁/踢下线入口没挂到 render，导致功能遗漏
   - 删除按钮虽包 NPopconfirm，但对 `roleCode === 'super_admin'` 没禁用、也没 loading 防双击
6. **UserList 中 NPopconfirm 实际逻辑**（B-P0-04 定义的 "逻辑错误"）：当前 trigger 按钮 onClick 为空函数 `() => {}` 是对的；但 Popconfirm 的「确认」按钮未与 handleDelete 的 loading 状态联动，加上用户账号如果是 `super_admin` 还允许点删除，会触发后端 `LastSuperAdminException` 异常返回——虽然后端拦了、但前端交互仍缺保护。

## Goals / Non-Goals

**Goals:**
1. **C-P0-04**：普通用户（仅登录态，无 system:*:manage 权限）调以下 10 个接口，**必须返回 Sa-Token 的 NotPermission → code != 200**（或走 GlobalExceptionHandler 统一处理）：
   - Role: GET/POST/PUT/DELETE/GET/{id} 5 接口
   - Menu: tree/create/update/delete/my 5 接口（my 另加 loginId 来源切换）
   - Auth: POST /kickout
2. **B-P0-04**：UserList 操作列 5 个入口齐备（修改/重置密码/删除/解锁/踢下线）；删除/重置/解锁/踢 4 个都有 Popconfirm；超管删除 disabled；所有写操作按钮有 loading 防双击。

**Non-Goals:**
- 不做角色/菜单前端管理页
- 不新增任何权限标识插入 SQL（如 DB 中缺 menu 数据，由管理员后续手工插入 system:role:manage）
- 不实现 AuthController 的 `/users/{id}/kickout` 与 `/kickout` 的路由统一（后续 P2 清理重复端点）

## Decisions

### D1 C-P0-04 权限标识对齐约定：`system:{模块}:manage`

采用**与 UserController 完全一致的三段式**：

| Controller | 模块 | 权限标识 | 接口范围 |
|------------|------|----------|----------|
| RoleController | role | `system:role:manage` | list / get / create / update / delete 全 5 个 |
| MenuController | menu | `system:menu:manage` | tree / create / update / delete 4 个写/管理读；my 不加标识（登录用户都能看自己的菜单，但要改用 StpUtil 取） |
| AuthController kickout | user | `system:user:manage` | POST /kickout 这 1 个 |

**替代方案**：按接口粒度拆分 `system:role:add/system:role:edit/...` → 否决：UserController 目前是单 manage 标识，全量拆分属后续权限精细化 P2；当前 P0 目标是「先堵住越权漏洞」，粗粒度最快闭环。

### D2 MenuController.myMenus 的 loginId 来源切换：Header → StpUtil

原代码：
```java
String loginId = request.getHeader(HeaderConstants.X_LOGIN_ID); // 伪造风险
```
改为：
```java
long loginId = StpUtil.getLoginIdAsLong(); // 经 Sa-Token 签名校验
```
- 如果未登录：`StpUtil.getLoginIdAsLong()` 抛出的 NotLoginException 已经在 GlobalExceptionHandler 配置（Line 60 左右）中映射为 `R.fail(BizCode.AUTH_TOKEN_MISSING)` 或统一鉴权 code，行为与原逻辑等价。
- 注意移除未使用 import：`HttpServletRequest`、`HeaderConstants`、`StringUtils` 三个（若项目 checkstyle 开启 UnusedImports，这步是编译/门禁过的必要）。

### D3 B-P0-04 NPopconfirm 危险操作 UI 对齐

操作列 render 统一结构：
```
操作列 = [
  修改（无Popconfirm，直接开modal）
  重置密码（包NPopconfirm→确认后开重置密码弹）
  解锁（包NPopconfirm，仅锁定态展示）
  踢下线（包NPopconfirm）
  删除（包NPopconfirm，超管时disabled）
]
```
防双击 loading：通过 `ref<Map<number, string>>` 记录 `{ [userId]: 'delete'|'kick'|...}` 指示当前哪一个操作在跑；对应按钮 `loading={loadingMap.value[row.id] === action}`。

**替代方案**：全局 Modal 统一二次确认（Naive UI NModal confirmText）→ 否决：NPopconfirm 是 Naive UI 对「行级操作」的原生交互，无需额外弹层，和现有删除按钮一致。

## 验收断言（两拍验证）

### C-P0-04 后端断言（Gateway 已启动 8080 + 普通用户 JWT）

```bash
# 普通用户拿自己的 JWT（无 system:role:manage）
JWT=eyJhbGciOi...

# 断言 1: 普通用户调 /roles 必须 403/非 200
curl -s -o /dev/null -w "%{http_code}\n%header{x-trace-id}\n" `
  -H "Authorization: Bearer $JWT" `
  http://localhost:8080/api/system/roles
# 预期 200 OK 但 jq 读 body: code != 200 (Sa-Token NotPermission 的全局响应码)

# 断言 2: /menus/tree 必须非 200
curl -s -H "Authorization: Bearer $JWT" http://localhost:8080/api/system/menus/tree `
  | jq -e '.code != 200'   # jq -e: code != 200 → exit 0，否则 exit 1

# 断言 3: 伪造 X-Login-Id 调 /menus/my（此时 Auth 不是 super_admin，但 Header 写 1）必须返回**自己**的菜单而非用户 1 的
curl -s -H "Authorization: Bearer $JWT" -H "X-Login-Id: 1" http://localhost:8080/api/system/menus/my `
  | jq -e '.data[].perms != "system:user:manage"'
# 预期：不会出现 system:user:manage（因为自己不是超管），Header 伪造失效
```

### B-P0-04 前端断言（pnpm dev 已启动）

```bash
# 打开 /system/users → 操作列检查 5 个按钮齐备
# 手工模拟：
#   - 普通账号行 → 删除按钮 enabled，点击弹出 Popconfirm 显示 "确认删除用户 xxx？"
#   - 超管（roleCode=super_admin）行 → 删除按钮 disabled，hover 显示 "超级管理员不可删除，请先降级角色"
#   - 锁定用户（lockUntil != null）→ 解锁按钮可见，踢下线/删除/重置都可见
#   - 正常用户 → 解锁按钮不可见
```
