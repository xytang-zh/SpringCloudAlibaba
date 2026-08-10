## Purpose

让菜单数据由数据库统一管理，前端左侧菜单与个人主页动态路由由接口返回的树形数据驱动，替代前端硬编码菜单。

## ADDED Requirements

### Requirement: 菜单作用域区分

系统 SHALL 在 `sys_menu` 表中以 `menu_scope` 字段区分菜单所属界面：`1`=首页公开菜单（游客可见），`2`=个人主页菜单（登录后按角色可见）。

#### Scenario: 首页菜单标记

- **WHEN** 查询作用域为 1 的菜单
- **THEN** 返回公开博客左侧菜单（首页/订阅/关注/收藏/历史）

#### Scenario: 主页菜单标记

- **WHEN** 查询作用域为 2 的菜单
- **THEN** 返回个人主页分组菜单（基础/内容管理/系统管理/运维及其子项）

### Requirement: 首页菜单查询

系统 SHALL 提供 `GET /api/system/menus/public` 接口，无需登录，返回首页公开菜单的树形结构。

#### Scenario: 游客获取首页菜单

- **WHEN** 未登录用户调用 `GET /api/system/menus/public`
- **THEN** 返回首页公开菜单树（首页/订阅/关注/收藏/历史），不要求认证

### Requirement: 当前用户主页菜单查询

系统 SHALL 提供 `GET /api/system/menus/my` 接口，依据请求头 `X-Login-Id` 识别当前登录用户，按「用户 → 角色 → 角色菜单」查询其可见的个人主页菜单并组装为树形返回；未携带有效 `X-Login-Id` 时 SHALL 返回未登录业务错误。

#### Scenario: 用户获取个人主页菜单

- **WHEN** 已登录用户调用 `GET /api/system/menus/my`
- **THEN** 返回该用户角色可见的个人主页菜单树（super_admin/ADMIN 含系统管理、运维分组，USER/AUTHOR 仅基础与内容管理分组）

#### Scenario: 未登录访问主页菜单

- **WHEN** 未携带 `X-Login-Id` 调用 `GET /api/system/menus/my`
- **THEN** 返回未登录业务错误（2xxx），前端据此跳转登录页

### Requirement: 菜单树结构

菜单树 SHALL 以 `menu_type=1` 的目录作为分组节点、`menu_type=2` 的菜单作为叶子节点组装；每个节点 MUST 携带路由 `path`、前端组件路径 `component`、图标 `icon` 与菜单名称，供前端渲染导航菜单与动态注册路由。

#### Scenario: 分组结构

- **WHEN** 后端组装个人主页菜单树
- **THEN** 目录节点包含其子菜单节点，菜单节点含 path/component/icon 字段

### Requirement: 前端菜单动态化

前端左侧菜单 SHALL 从接口拉取数据渲染，禁止继续使用硬编码菜单数据；个人主页路由 SHALL 在登录后依据菜单树动态注册到 Vue Router（`addRoute`），未被分配给当前角色的菜单页 SHALL 不可访问。

#### Scenario: 登录后动态渲染菜单

- **WHEN** 登录用户进入个人主页
- **THEN** 左侧菜单渲染为接口返回的分组/菜单树，且仅注册该用户可见的动态路由

#### Scenario: 越权访问未分配菜单

- **WHEN** 登录用户直接输入 URL 访问其角色未分配的菜单页
- **THEN** 路由守卫拦截并重定向到其有权限的默认页（如个人资料）

### Requirement: 角色菜单分配

系统 SHALL 预置角色-菜单分配：`super_admin` 与 `ADMIN` 分配全部个人主页菜单（基础/内容管理/系统管理/运维），`USER` 与 `AUTHOR` 仅分配基础与内容管理分组；首页公开菜单 SHALL 不参与角色分配。

#### Scenario: 管理员可见全部菜单

- **WHEN** 以 super_admin 或 ADMIN 角色用户查询主页菜单
- **THEN** 返回包含系统管理、运维分组在内的全部个人主页菜单

#### Scenario: 普通用户仅见内容菜单

- **WHEN** 以 USER 或 AUTHOR 角色用户查询主页菜单
- **THEN** 返回仅含基础与内容管理分组的菜单树，不含系统管理与运维分组

### Requirement: 菜单数据初始化

系统 SHALL 通过 Flyway 迁移脚本在服务启动时自动插入全部菜单数据与角色-菜单分配，脚本 SHALL 幂等（重复执行不产生重复数据）。

#### Scenario: 首次启动自动初始化

- **WHEN** 数据库为空时启动 system 服务
- **THEN** Flyway 自动填充 `sys_menu` 与 `sys_role_menu` 数据，无需人工执行