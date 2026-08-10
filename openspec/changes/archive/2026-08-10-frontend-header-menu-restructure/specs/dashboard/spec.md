## MODIFIED Requirements

### Requirement: 登录后统一跳转个人主页

系统 SHALL 在用户登录成功后统一跳转到 `/home` 个人主页用户中心，无论用户角色（USER/AUTHOR/ADMIN）如何；未登录用户访问 `/home` 或任何受保护页面 SHALL 重定向到登录页，登录成功后返回原目标页面。用户中心视图组件 SHALL 按业务域分组组织（`home`/`article`/`comment`/`system`/`stats`/`monitor`），不再使用 dashboard 命名。

#### Scenario: 普通用户登录进入个人主页

- **WHEN** 刚注册的普通用户（USER 角色）通过账号密码登录成功
- **THEN** 系统跳转到 `/home` 页面，展示基于动态菜单的用户中心布局与菜单

#### Scenario: 管理员登录进入个人主页

- **WHEN** 管理员（ADMIN 角色）登录成功
- **THEN** 系统跳转到 `/home` 页面，同时展示用户中心菜单与管理菜单

#### Scenario: 未登录访问个人主页

- **WHEN** 未登录用户直接访问 `/home` URL
- **THEN** 系统重定向到登录页，登录成功后返回 `/home`

## ADDED Requirements

### Requirement: 用户中心视图组件契约

系统 SHALL 在数据库 `system_menu` 表中使用业务域分组路径作为 `component` 字段值（如 `home/Profile`、`article/Write`、`system/UserList`），禁止使用 `dashboard/{X}` 前缀；`path` SHALL 保持 `/home/*` 简洁风格（如 `/home/profile`、`/home/write`、`/home/admin/users`）。前端动态路由 SHALL 依据 `component` 字段按 `views/{component}.vue` 懒加载对应视图组件。

#### Scenario: 菜单 component 为业务域路径

- **WHEN** 管理员查看个人主页左侧菜单或系统菜单数据
- **THEN** 每个 MENU 菜单项的 component 为业务域路径之一（home/article/comment/system/stats/monitor），无任何 dashboard 前缀

#### Scenario: 动态路由按 component 加载视图

- **WHEN** 用户进入个人主页某菜单对应页面
- **THEN** 前端按 component 字段映射 `views/{component}.vue` 懒加载并渲染对应页面；corresponding 视图缺失时回退到个人资料页