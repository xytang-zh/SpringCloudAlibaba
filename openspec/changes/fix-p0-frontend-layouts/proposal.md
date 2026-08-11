# Proposal: Fix P0 Frontend Layouts & Route Guards (Change C)

## 1. Why（问题/机会陈述）

**P0 问题清单 7 项（合并 1 个 Change C 减少反复适配）：**

| 编号 | 问题标题 | 根因（一句话） | 影响 |
|------|----------|----------------|------|
| A-P0-01 | 布局顶栏视觉割裂：DefaultLayout vs PublicLayout 顶栏不统一 | `DefaultLayout.vue` 手写 `<header>` vs `PublicLayout.vue` 复用 `<NavBar/>`；路由实际**未引用 DefaultLayout**（死代码）但文件存在会误导后续新增路由选错布局 | 首页 ↔ 搜索/详情页 顶栏突变；z-index 不一致引发浮层遮挡 |
| A-P0-02 | DashboardLayout 双重卡片嵌套导致边框过厚 + 空 style 块 | 历史版本外层面板 `n-card bordered=true` 与内层页面 `n-card bordered=true` 叠加；`DashboardLayout.vue:L76` 残留空 `<style scoped>` | 后台页面边框厚 2px 不协调；Write.vue ↔ Profile.vue 切换视觉跳变 |
| A-P0-04 | Shortcut 类定义后未使用，各页面自行组合样式 | `@sca/uno-preset` 定义 `card / card-hover / page-title / section-title` 四组 shortcuts，模板层未建立替换约定，开发习惯写死长原子类 | Token → 页面链路断；后续调卡片阴影/圆角需全仓 grep 硬替换 |
| B-P0-01 | 动态路由兜底直接重定向 `/` 导致首次访问时序竞争 | `router/index.ts:L65` `redirect: '/'` 把 `/home/xxx` 未注册时重定向到 `/`，守卫 `redirectedFrom` 恢复分支与浏览器历史产生冲突 | 直接 URL 访问 `/home/profile` 白屏或落到首页；**验收 L550-554** 5 条全不通过 |
| B-P0-02 | 菜单拉取失败时子路由不存在导致重定向死循环 | `ensureDynamicRoutes:L154-160` fetchMenus 失败时 addRoute 空的 `/home`，`/home/profile` 作为子路由不存在 → 兜底 `redirect:'/'` → 守卫又识别为登录态 → 调 ensureDynamicRoutes（空）→ 又兜底…… | 后端 `/menus/my` 挂或 Nacos 配错时用户浏览器卡死；用户只能清 Cookie |
| B-P0-05 | request.ts 跳登录用 window.location 硬跳转，丢失 SPA 状态 | `@sca/api request.ts:L135` + `NavBar.vue:L220` + `DashboardLayout.vue:L73` 三处 `window.location.href` 全页刷新 | 半填表单/滚动位置/Pinia 非持久化字段 全丢失；登录后只能靠 redirect query 回跳，返回栈被污染 |

**Blocked 两项暂缓（Change C 不做）：**
- **B-P0-03**：依赖 `C-P1-03 缺少 Refresh Token 刷新端点`（checklist ⏳）。后端无 `/refresh-token` 接口，前端刷新队列无法联调。
- **A-P0-03**：依赖 `A-P1-03 功能色缺失 Token 定义`（checklist ⏳）。缺 `success/danger/warning/brand-500` 等目标 Token，替换时无靶值。

## 2. What Changes（变更范围）

### 2.1 删除与清理
1. 删除 `vue-web-ui/src/layouts/DefaultLayout.vue`（死代码，router 中无引用）。
2. 删除 `DashboardLayout.vue:L76` 空 `<style scoped lang="scss"></style>` 块。
3. 检查 `import.meta.glob` 与 TS `noUnusedLocals`，无遗留警告。

### 2.2 布局统一 A-P0-01
- 保留 `PublicLayout.vue` 作为全站公开页唯一布局；首页 `/` 已在 `router/index.ts:L17-52` 绑定 PublicLayout，无需再改（对齐 Spec 方案 A）。
- 全局搜 `DefaultLayout` import/引用，清空残余引用。

### 2.3 Dashboard 双卡片厚度 A-P0-02（补齐当前代码未达标处）
- 侧栏卡片（L17）`border-gray-100` 硬编码 → `border-neutral`（Token 化对齐 PublicLayout）。
- 外层右内容面板（L27）`shadow-card` 保留 + `bordered=false`（Spec 要求）。
- 内部页面卡片（L40）bordered=true 保留；Write/Drafts 等 `meta.noCard=true` 继续外层无边框面板满宽。
- 外层容器（L2）`bg-gray-50` → `bg-page`（对齐 A-P0-03 提前铺垫的 Token 路径）。

### 2.4 Shortcut 类替换 A-P0-04（4 类 shortcuts + 页面级批量替换）
- **card** (`bg-card rounded-lg border border-neutral border-solid shadow-card`)：
  - 替换 DashboardLayout L27 `rounded-lg shadow-card` → `class` 前插入 `card`；
  - 替换侧栏卡片 L9 同等长原子类；
  - 替换 PublicLayout L16 `n-card` 外层容器同等原子（如包装 class 存在）。
- **card-hover**（`transition-all duration-200 hover:shadow-hover hover:-translate-y-0.5`）：列表行 hover 效果位（AuthorCard/ArticleCard 等）若存在对应手写原子 → 替换。
- **page-title**（`text-xl font-semibold text-text1`）：Profile/Write/UserList 等页面一级标题手写替换。
- **section-title**（`text-base font-semibold text-text2`）：页面内 Section 标题手写替换。
- 验收：`grep -r "text-xl font-semibold" --include="*.vue" src/` 结果从 N 条 → 0 条（被 `page-title` 替代）。

### 2.5 路由兜底 B-P0-01 + B-P0-02（同改 `ensureDynamicRoutes`，合并避免冲突）
1. 新建 `vue-web-ui/src/views/NotFound.vue`：
   - 采用 PublicLayout 单栏风格；居中显示 `404` + 文案"页面不存在或已被移动"；返回首页 `<n-button>` 点击 `router.push('/')`；5 秒后自动 `router.replace('/')`（可关闭，meta 配置关闭按钮）。
2. `router/index.ts:L62-66` 兜底路由：`redirect: '/'` → `component: () => import('@/views/NotFound.vue')`。
3. 守卫 `beforeEach` 重写（对齐 spec L523-529）：
   - L190 原 `originalPath = to.redirectedFrom?.path ?? to.path` 保留；
   - **新逻辑**：若 `getToken()` && `originalPath.startsWith('/home')` && `!hasRoute('HomeCenter')` → await `ensureDynamicRoutes()`；
     - 如果 `ensureDynamicRoutes` 成功但 buildDashboardChildren 仍为空（fetchMenus OK 但菜单为空，如新用户）→ 兜底加一个静态 `profile` 子路由（指向 `home/Profile`）避免 /home/profile 不存在再兜底；
     - 如果 `ensureDynamicRoutes` fetchMenus 抛错（B-P0-02）→ `addRoute` `/home` 时强制挂静态 `{ path: 'profile', name: 'HomeProfileFallback', component: lazyServiceView('home/Profile') }`，并 `console.warn` 标记 `menus_error=1`；
   - 重新匹配：`return { path: originalPath, replace: true }`（**必须 replace**，防历史死循环）。
4. ensureDynamicRoutes 内部加「失败计数器」（模块级变量 `_dynRouteFailOnce`）：连续失败 1 次后不再调 fetchMenus，避免循环打接口。
5. addRoute 成功 hasRoute('HomeCenter')=true 后清理 `_dynRouteFailOnce`。

### 2.6 SPA 登录跳转 B-P0-05（替换 window.location.href）
**问题：`@sca/api` 包不能直接依赖应用层 router（循环依赖 + 包边界越界）。采用「注册回调」模式（对齐 request.ts 现有 registerMessageHandler 架构）：**

1. `request.ts` 新增：
   - 声明 `let redirectFn: ((path: string) => void) | null = null`
   - 导出 `registerRedirectHandler(fn: (path: string) => void)`（应用层启动时注入 router.push）
   - `redirectToLogin()` L132-136 改写：若 `redirectFn` 存在 → 调 `redirectFn(``/login?redirect=${encodeURIComponent(path+search)}``)`；**否则** fallback 原 `window.location.href`（兼容测试环境 / 未注入时不崩）。
2. `vue-web-ui/src/main.ts`（或 `src/App.vue onMounted`）：应用启动后注册两个回调：
   - `registerMessageHandler(naiveUIMessage)`（存量保持）
   - `registerRedirectHandler((path) => router.push(path))`（新增 SPA 跳转）
3. `NavBar.vue:L220` Logout → 原 `window.location.href = '/'` → `router.push('/')`（组件内有 useRouter 能力）。
4. `DashboardLayout.vue:L73` handleLogout → 同上 `router.push('/')`。
5. 登出后若路由在受保护页，守卫会自动再跳一次登录（双保险）。

## 3. Capabilities（新/增强能力）
- 用户直接 URL 输入 `/home/profile` → 100% 命中个人资料页（无白屏/回跳）。
- 菜单拉取失败（/menus/my 5xx）→ 自动降级显示个人资料页（不会死循环/白屏），console.warn 提示。
- 会话过期（21007 Token 过期）→ request.ts 内 `router.push('/login?redirect=...')`，保留 SPA 所有 Pinia 状态（用户昵称、主题配置等）+ 半填表单（若组件 keep-alive）。
- 新路由 NotFound 页，公开/登录态一致风格；后退按钮不会再回到 NotFound（replace）。

## 4. Impact（影响面）
| 模块 | 影响程度 | 兼容性 | 说明 |
|------|----------|--------|------|
| layouts（DefaultLayout 删） | 中 | 向后兼容（原无引用） | 需 grep 全仓确保没人动态 import('DefaultLayout') |
| router/index.ts + NotFound 新文件 | 大 | 需回归测试 5 条验收 | 首次进入 /home/* 行为变化最大 |
| @sca/api request.ts（registerRedirectHandler） | 中 | 100% 向后兼容（fallback 原 window.location 逻辑） | 未注入回调时行为与修复前一致 |
| UnoCSS shortcuts 替换（A-P0-04） | 中 | 等价替换 | 只替换原子类，视觉无差异（DevTools 可能看到 `class=card` 非展开串） |

## 5. Non-Goals（明确不做）
1. ❌ **B-P0-03 Token 刷新队列**：Blocked by C-P1-03（后端 Refresh Token 端点 checklist⏳），Change C 不碰；未来 Change "fix-p0-token-refresh" 单独承接。
2. ❌ **A-P0-03 Hex→Token 全量替换**：Blocked by A-P1-03（功能色 Token 定义 checklist⏳）。
3. ❌ 新路由 meta.layout 动态分发框架（目前只需要保留 PublicLayout/DashboardLayout 两套，够用）。
4. ❌ router.addRoute 路径名大小写兼容（后端菜单 component 字段已经约定 PascalCase）。
5. ❌ 不在 `NotFound.vue` 增加"搜索框/推荐文章/客服"等增强（P0 只要求功能可用）。
