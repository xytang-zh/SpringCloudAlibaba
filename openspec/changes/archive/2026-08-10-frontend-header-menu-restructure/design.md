## Context

当前用户中心视图位于 `vue-web-ui/src/views/dashboard/*.vue`（14 个页面），菜单表 `system_menu.component` 为 `dashboard/Profile` 式路径，前端 `router/index.ts` 用 `import.meta.glob('../views/dashboard/*.vue')` 按 component 懒加载。顶栏 `NavBar.vue` 为统一 `gap-3`（12px）间距，搜索框 `flex-1 max-w-md` 居中；首页 `Home.vue` 工具条为「左侧"文章"标题 + 右侧最新/最热」。动机见 proposal.md - Why。

约束：`path` 保持 `/home/*`（守卫依赖 `/home` 前缀触发动态路由注册）；`component` 为纯透传字段，后端菜单服务无需改动；前端视图必须经 `@sca/api` 与懒加载。

## Goals / Non-Goals

**Goals:**
- 顶栏搜索框居中，logo↔搜索框 50px、搜索框↔右侧图标 20px。
- 首页最新/最热移至工具条左侧并去除"文章"文本。
- 退出登录后整页刷新回首页（NavBar 与 DashboardLayout 行为统一）。
- 用户中心视图按业务域分组（home/article/comment/system/stats/monitor），`system_menu.component` 同步为业务域路径，全链路无 dashboard 命名。

**Non-Goals:**
- 不改动 `system_menu.path`、菜单项集合、角色权限模型与后端接口（组件路径纯透传）。
- 不新增/删除页面能力，仅迁移文件位置与调整布局间距。
- 不引入新前端目录规范以外的目录结构（不进 Apps 拆分）。

## Decisions

### D1. 视图目录按业务域分组（用户已选方案 A）

```
views/
├── home/            # 个人中心直达域
│   ├── Profile.vue  Password.vue  Follows.vue  Favorites.vue  Likes.vue  History.vue
├── article/         # 文章域
│   ├── Write.vue  MyArticles.vue  Drafts.vue
├── comment/         # 评论域
│   ├── MyComments.vue  Manage.vue        # Manage 承载评论管理(admin)
├── system/          # 系统管理(admin)
│   └── UserList.vue
├── stats/Stats.vue
└── monitor/Monitor.vue
```

- **component 映射**：`home/Profile`、`article/Write`、`comment/Manage`、`system/UserList`、`stats/Stats`、`monitor/Monitor` 等。
- **替代方案（已否决）**：B 聚合域（center/content/admin，粒度粗、目录少但语义模糊）；C 与后端服务对齐（blog/system 顶层，嵌套深、与前端页面组织脱节）。用户选定 A：语义清晰、深度适中、与菜单分组（基础/内容管理/系统管理/运维）天然对应。

### D2. path 保持 /home/* 简洁（用户已选）

`/home/profile`、`/home/write`、`/home/admin/users` 不变。替代方案「按域细分 /home/article/write」路径更长且需同步守卫与 `toRouteName` 逻辑，收益低，否决。

### D3. 顶栏间距：外层 flex + 显式 margin

将 `NavBar.vue` 外层 `gap-3` 保留（汉堡↔logo 间距），logo 按钮加 `mr-[50px]`，右侧 `.nav-actions` 区加 `ml-[20px]`；搜索框容器维持 `flex-1 max-w-md` 实现水平居中。三区布局：

```
[汉堡] [logo] --50px-- [搜索框 flex-1 居中] --20px-- [加号 消息 头像/登录]
```

替代方案：`gap-3` 改 `gap-[50px]/gap-[20px]` 无法区分左右两侧不等距，否决。

### D4. 动态路由契约：glob 全视图收集

`router/index.ts` 的 `dashboardViews` 由 `../views/dashboard/*.vue` 改为 `../views/**/*.vue`（递归收集业务域视图），`lazyDashboardView` 不变（仍按 `../views/{component}.vue` 取 loader），回退组件由 `@/views/dashboard/Profile.vue` 改为 `@/views/home/Profile.vue`。`component` 字段 `home/Profile` 天然映射 `../views/home/Profile.vue`。

### D5. 退出刷新：整页重载

`userStore.logout()` 后 `window.location.href = '/'`（整页刷新，完全重置前端状态），NavBar 的 `handleLogout` 与 DashboardLayout 的 `handleLogout` 统一。替代方案 `router.push('/') + location.reload()` 冗余，否决。

### D6. 首页工具条左置排序

`Home.vue` 工具条由 `justify-between`（左标题右排序）改为左对齐：移除 `<h2>文章</h2>`，`n-radio-group`（最新/最热）置于左侧。

## Risks / Trade-offs

- [视图迁移后散落引用未同步] → 实施时全局 grep `views/dashboard`、`dashboard/` 确认仅剩 router 注释与 SQL；types/Menu.java 注释一并更新。
- [已有库 component 仍是 dashboard/ 前缀，动态路由加载失败] → Migration Plan 提供逐行 UPDATE（见下），并保留回退组件兜底。
- [glob 全视图收集致构建包含无关 chunk] → `import.meta.glob` 全量收集仅影响打包分块，页面本身仍按需懒加载，可接受。
- [SQL 幂等入参与已有库迁移不一致] → 初始化 INSERT 需要同步为业务域 component；已有库执行独立 UPDATE 迁移。

## Migration Plan

1. **前端**：`git mv` 将 `views/dashboard/*.vue` 迁移至业务域目录（见 D1 映射），更新 `router/index.ts`（glob + 回退 + 注释）、`NavBar.vue`（间距 + 退出刷新）、`Home.vue`（工具条）、`DashboardLayout.vue`（退出刷新）。
2. **全新库**：直接修改 `script/sql/mysql/04-sca-system-tables.sql` 中 14 行菜单 INSERT 的 component 值，并更新第 182 行 UPDATE。
3. **已有库**：执行迁移 UPDATE（按 id 将 component 改为业务域路径）：
   ```sql
   UPDATE system_menu SET component = 'home/Profile'      WHERE id = 2101;
   UPDATE system_menu SET component = 'home/Password'     WHERE id = 2102;
   UPDATE system_menu SET component = 'article/MyArticles' WHERE id = 2103;
   UPDATE system_menu SET component = 'article/Drafts'    WHERE id = 2104;
   UPDATE system_menu SET component = 'article/Write'     WHERE id = 2105;
   UPDATE system_menu SET component = 'home/Favorites'    WHERE id = 2107;
   UPDATE system_menu SET component = 'home/Likes'        WHERE id = 2108;
   UPDATE system_menu SET component = 'comment/MyComments' WHERE id = 2109;
   UPDATE system_menu SET component = 'home/Follows'      WHERE id = 2110;
   UPDATE system_menu SET component = 'home/History'      WHERE id = 2112;
   UPDATE system_menu SET component = 'system/UserList'   WHERE id = 2113;
   UPDATE system_menu SET component = 'comment/Manage'    WHERE id = 2115;
   UPDATE system_menu SET component = 'stats/Stats'       WHERE id = 2116;
   UPDATE system_menu SET component = 'monitor/Monitor'   WHERE id = 2117;
   ```
4. **回滚**：前端 `git revert` 迁移提交；SQL 反向 UPDATE 恢复 dashboard 前缀 component。

## Open Questions

无（目录结构、path、退出行为均已由用户确认）。