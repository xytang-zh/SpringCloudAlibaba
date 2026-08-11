# Design: Fix P0 Frontend Layouts & Route Guards (Change C)

## 1. Context（背景与约束）

### C1. 技术栈基线
- 前端：Vue 3.5 + Naive UI + UnoCSS（`@sca/uno-preset`）+ Pinia + Vite + TS strict；pnpm 9
- 路由：`createWebHistory` 模式，个人主页 `/home/*` 为动态路由（后端 /menus/my 驱动 addRoute）
- 包结构（packages/api：`@sca/api` + `@sca/utils` + `@sca/types` + `@sca/uno-preset`（design Tokens 定义），包之间严格边界：api 包不可 import 应用内部 router（循环依赖红线）

### C2. OpenSpec 红线 三条红线（严格遵守）
- 不新增任何 npm 包（对齐 request.ts L132~L132 必须 "不引入任何新增 npm 包" B-P0-01 技术要求 L533）
- 不使用 `import.meta.env` 私自定义环境变量（仅使用存量 `VITE_API_BASE_URL` 保持不变）
- A-P0-04 shortcuts 的替换不改变视觉效果（等价替换）

### C3. 项目现存问题上下文
1. router/index.ts:L62~L66 兜底 `redirect: '/'` 已经在 spec 已经造成：首次访问 /home 产生 redirectedFrom → 返回首页。
2. ensureDynamicRoutes 幂等设计已经通过 `hasRoute('HomeCenter')` 实现。
3. request.ts 已经提供「注册回调模式」：已成功应用 `registerMessageHandler`（消息注入），可作为 redirect 注入沿用统一模式。
4. DefaultLayout.vue 实际在项目代码中搜索引用（无路由引用它），但可能存在未来误引用风险。

### C4. 部署与回滚
- 所有变更均为纯前端：Vite 热更新，立即生效；
- 回滚方案：NotFound 一旦路由兜底恢复 redirect:'/'，重新运行恢复，错误立即恢复历史回退到修复前。

## 2. Goals / Non-Goals

**Goals（本轮必须达成：**
- G1：DefaultLayout 删除清理：A-P0-01 布局/搜索页切换顶栏无视觉跳变（通过统一使用 PublicLayout 已统一 + NavBar）
- G2：DashboardLayout 双卡片清理：A-P0-02 删除空 `L76 style 块 + 侧栏 border-neutral 对齐
- G3：Shortcut 落地：A-P0-04 全仓 `text-xl font-semibold` 等 4 组典型手写原子 → shortcuts 替换。
- G4：动态路由兜底可用：B-P0-01 验收 5 条全通过 + B-P0-02 5 条拉菜单失败降级（5s 内进入 /home/profile 正常；无重定向死循环
- G5：SPA 跳转无刷新：B-P0-05 会话过期跳转登录 Pinia store token 清理 + 半填表单 + 页面滚动（如果组件未刷新则保留）

**Non-Goals：**
- NG1：B-P0-03（Blocked C-P1-03）不在范围（见 proposal Non-Goals 1）
- NG2：A-P0-03 A-P1-03不在Blocked 不在范围

## 3. Decisions（重要设计决策）

**D1. A-P0-01 方案选择：选 Spec 方案 A 统一 PublicLayout
- Rationale：router/index.ts 已经 `/` 绑定 PublicLayout，DefaultLayout 无引用直接删除，与 Spec L318 推荐一致。
- Alternatives：方案 B 反向 DefaultLayout 的 header 替换 NavBar 成本高，无收益为未使用的代码维护。

**D2. B-P0-01/B-P0-02 合并同一修改：ensureDynamicRoutes 守卫二次重试 + replace true**
- Rationale：Spec.L689 交叉依赖矩阵明确「B-P0-01 与 B-P0-02 同改 ensureDynamicRoutes 同一人一次改完」。
- Alternatives：分 2 个 commit 易冲突，同一文件 2 次改动。

**D3. B-P0-05 跳转模式选择：回调注入不直接 引用 router
- Rationale：@sca/api 包边界不能越界，不能直接 应用内 router，统一走 register 模式，注册回调完全 对齐现有 registerMessageHandler（架构一致）。
- Alternatives：把 request.ts 抛 window Event 事件 → router 监听事件。
- Tradeoffs：事件方式容易漏监听。回调模式语义清晰。

**D4. NotFound 组件与布局统一
- Rationale：Spec.B-P0-01 L535-538 明确：公开布局 PublicLayout 风格 + 文案 + 返回首页按钮统一。

**D5. A-P0-04 替换范围：4 组 shortcuts 全替换
- Rationale：定义：card / card-hover / page-title / section-title 。**D5是定义的唯一4组。
- Alternatives：扩大到全局 hex 替换。
- Tradeoffs：扩大替换范围容易误替换风险增高 A-P0-03 A-P1-03 Blocked，因此仅替换 4 组。

## 4. 三章两拍验收脚本（设计自检脚本）

### 4.1 章三脚本：布局与 Shortcuts 替换
```bash
cd d:\WorkSpace\Projects\sca-fullstack-lab\vue-web-ui
# 1. A-P0-01 检查
Get-ChildItem -Recurse -Include *.vue,*.ts src | Select-String "DefaultLayout"  # 应该0结果
# 2. A-P0-02 检查空 style 块
Get-Content src\layouts\DashboardLayout.vue | Select-String "<style scoped"  # Count 1 只有 1段（无空）
# 3. A-P0-04 检查 page-title 手写原子
pnpm typecheck  # typecheck 通过
git grep -n "text-xl font-semibold" --include="*.vue" src/  # count = 0（非 0 表示替换未完成
git grep -n "bg-card rounded-lg border" --include="*.vue" src/  # 手写被 'class="card"' 取代
```

### 4.2 章二脚本：路由与动态路由
```bash
cd vue-web-ui
# B-P0-01 直接通过 1:
pnpm dev  # 启动开发服务
# 浏览器直接访问 http://localhost:5173/home/profile → 应该直接进入个人资料
# 访问 http://localhost:5173/home/xyz-not-exist → 显示 NotFound 页面无重定向循环
# B-P0-02 脚本：在 userStore.fetchMenus 处 mock throw Error()，访问 /home → 应进入 /home/profile 兜底页（无死循环）
```

### 4.3 章三脚本：SPA 跳转无刷新跳转
```bash
# B-P0-05：mock 后端 返回 21007（Token 过期）响应：
# 1. 打开 /home/profile 修改昵称表单填入（未提交）
# 2. F12 Application 删除 localStorage Token
# 3. 点「提交 → 触发 API 返回 21007：
# 预期:   → ① 清理 Token
# ② router.push 跳转 /login?redirect=...
# ③ Pinia store 中 state 保留（userInfo 剩余字段保留（如果未重置）
```
