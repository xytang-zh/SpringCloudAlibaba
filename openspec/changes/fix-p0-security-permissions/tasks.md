## 1. C-P0-04 后端：3 个 Controller 权限注解补齐 + myMenus Header 信任移除

> 关联 Spec：[spec.md § C-P0-04](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/spec.md#c-p0-04)

### 任务 1.1 RoleController 加 `@SaCheckPermission("system:role:manage")`
- [x] 1.1.1 `RoleController.java` 引入 `import cn.dev33.satoken.annotation.SaCheckPermission;`
- [x] 1.1.2 为 `list()` / `get()` / `create()` / `update()` / `delete()` 5 个方法每个都加注解
- [x] 1.1.3 验收：`mvn -T 1C compile -pl spring-cloud-services/spring-cloud-system -am -DskipTests` & checkstyle:check（BUILD SUCCESS，0 violations）

### 任务 1.2 MenuController 加权限注解 + 改写 myMenus 取 loginId
- [x] 1.2.1 `MenuController.java` 引入 `import cn.dev33.satoken.annotation.SaCheckPermission;` 和 `import cn.dev33.satoken.stp.StpUtil;`
- [x] 1.2.2 `tree()` / `create()` / `update()` / `delete()` 4 个方法加 `@SaCheckPermission("system:menu:manage")`
- [x] 1.2.3 **myMenus 方法改造**：删除 `HttpServletRequest request` 参数与 `HeaderConstants` / `StringUtils` / `AuthException` / `BizCode` import；方法内改为 `long loginId = StpUtil.getLoginIdAsLong();`；最终 return 调用 `menuService.listMenusByUserId(loginId)`
- [x] 1.2.4 验收 1：`mvn -T 1C compile -pl spring-cloud-services/spring-cloud-system -am -DskipTests` + checkstyle:check（0 violations）
- [x] 1.2.5 验收 2：`grep -n "request.getHeader" MenuController.java` → 空（Header 信任彻底移除）

### 任务 1.3 AuthController.kickout 加权限注解
- [x] 1.3.1 `AuthController.java` 引入 `import cn.dev33.satoken.annotation.SaCheckPermission;`
- [x] 1.3.2 `kickout(@RequestBody KickoutDTO dto)` 方法上加 `@SaCheckPermission("system:user:manage")`
- [x] 1.3.3 验收：`mvn -T 1C compile -pl spring-cloud-auth -am -DskipTests` + checkstyle:check（0 violations）

### 任务 1.4 后端门禁 & 权限断言（Gateway + System 两服务已启动）
- [ ] 1.4.1 对 GateWay 8080 跑 curl + jq 断言（需本地服务启动；当前阶段服务未运行，待上线 PR 合并时跑）
- [x] 1.4.2 启动本地 JUnit：当前项目暂无 UserControllerTest 用例，mvn -DfailIfNoTests=false exit 0

---

## 2. B-P0-04 前端：UserList.vue 操作列完整化 & 危险操作二次确认

> 关联 Spec：[spec.md § B-P0-04](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/spec.md#b-p0-04)

### 任务 2.1 操作列补齐 5 个入口 + 解锁条件展示
- [x] 2.1.1 读 `isLocked(row)` 工具函数（已存在，statusText 里用到）
- [x] 2.1.2 actions 数组扩容顺序：
  1. `btn('修改', () => openEdit(row))`
  2. **`NPopconfirm` 包「重置密码」→ 点确认后 `onResetConfirmed(row)`（二次确认后再开重置密码弹窗）**
  3. **`NPopconfirm` 包「解锁」→ 点确认后 `handleUnlock(row)`，仅 `isLocked(row)` 时 push**
  4. **`NPopconfirm` 包「踢下线」→ 点确认后 `kick(row)`**
  5. **已有「删除」NPopconfirm**，超管 disabled + Popconfirm 文案区分超管/普通用户（超管时显示警告）
- [x] 2.1.3 所有新增的 Popconfirm trigger 与删除保持一致结构：onPositiveClick 调实际函数 + trigger 带 loading prop

### 任务 2.2 防双击 loading 机制
- [x] 2.2.1 顶部新增 `const actionLoading = ref<Record<string, string>>({})`（key=`${userId}`, value=动作名 `'delete'|'kick'|'reset'|'unlock'`）
- [x] 2.2.2 `handleDelete` / `handleUnlock` / `kick` 三个函数统一包 try/finally loading 防并发
- [x] 2.2.3 所有 4 个危险按钮的 `loading` prop 设置为 `actionLoading.value[String(row.id)] === '对应动作'`；删除超管时 `disabled = row.roleCode === 'super_admin'`，并展示 `title` tooltip 「超级管理员不可删除，请先降级角色」

### 任务 2.3 前端门禁 & 类型检查
- [x] 2.3.1 `cd vue-web-ui ; pnpm typecheck`（vue-tsc --noEmit exit 0）
- [x] 2.3.2 `cd vue-web-ui ; pnpm build`（24.65s 打包成功，UserList chunk 88.81 kB gzip 27.02 kB）
- [x] 2.3.3 验收 3：代码自查 git diff 确保：
  - 「解锁」按钮仅在 `isLocked(row)` 时渲染
  - 删除 super_admin 按钮带 disabled + title tooltip
  - 4 个写操作（重置密码/解锁/踢下线/删除）全部 `NPopconfirm` onPositiveClick 才真正发 API 或开弹窗

---

## 3. 收尾 & 回写 checklist

### 任务 3.1 质量门禁与提交（按 Git 规范）
- [ ] 3.1.1 后端：`mvn checkstyle:check -pl spring-cloud-auth,spring-cloud-services/spring-cloud-system`（exit 0）
- [ ] 3.1.2 前端：`pnpm lint` 若项目已配（如无则跳过）
- [ ] 3.1.3 Git 提交（首行格式规范）：
  ```
  fix(system+auth+web): [C-P0-04] Role/Menu/kickout 接口补权限注解 & [B-P0-04] UserList 操作列完整化+Popconfirm
  Body:
  - [C-P0-04] Role/Menu 共 9 接口加 @SaCheckPermission，Menu.myMenus 改用 StpUtil 取 loginId 去 Header 信任
  - [C-P0-04] Auth.kickout 加 @SaCheckPermission(system:user:manage)
  - [B-P0-04] UserList 操作列扩容：重置密码/解锁/踢下线三个 Popconfirm；删除超管 disabled；全局防双击 loading
  See openspec/specs/project-audit-issues/spec.md#c-p0-04
  See openspec/specs/project-audit-issues/spec.md#b-p0-04
  ```

### 任务 3.2 checklist 同步
- [ ] 3.2.1 打开 `openspec/specs/project-audit-issues/issues-checklist.md`：
  - [C-P0-04] 状态：🔄 处理中 → ✅ 已修复待验；认领：Trae；实际工时：0.5；关联 Commit：粘贴本 Commit Hash
  - [B-P0-04] 状态：🔄 处理中 → ✅ 已修复待验；认领：Trae；实际工时：0.5；关联 Commit：粘贴本 Commit Hash
- [ ] 3.2.2 跑三文件联动一致性自检（tasks.md §7.5）
