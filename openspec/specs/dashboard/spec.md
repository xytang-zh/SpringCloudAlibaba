## Purpose

定义单应用架构下登录后的权限化 dashboard 用户中心：所有角色登录成功后进入统一 dashboard 页面，按角色渲染菜单、页面与接口权限，未登录访问受保护页面时重定向登录。

## Requirements

### Requirement: 登录后统一跳转个人主页

系统 SHALL 在用户登录成功后统一跳转到 `/home` 个人主页页面（内部重定向 `/home/profile`），无论用户角色（USER/AUTHOR/ADMIN）如何；未登录用户访问 `/home` 或任何受保护页面 SHALL 重定向到登录页，登录成功后返回原目标页面。用户中心视图组件 SHALL 按业务域分组组织（`home`/`article`/`comment`/`system`/`stats`/`monitor`），不再使用 dashboard 命名。

#### Scenario: 普通用户登录进入个人主页

- **WHEN** 刚注册的普通用户（USER 角色）通过账号密码登录成功
- **THEN** 系统跳转到 `/home` 页面，展示用户中心布局与菜单

#### Scenario: 管理员登录进入个人主页

- **WHEN** 管理员（ADMIN 角色）登录成功
- **THEN** 系统跳转到 `/home` 页面，同时展示用户中心菜单与管理菜单

#### Scenario: 未登录访问个人主页

- **WHEN** 未登录用户直接访问 `/home` URL
- **THEN** 系统重定向到登录页，登录成功后返回 `/home`

### Requirement: 用户中心视图组件契约

系统 SHALL 在数据库 `system_menu` 表中使用业务域分组路径作为 `component` 字段值（如 `home/Profile`、`article/Write`、`system/UserList`），禁止使用 `dashboard/{X}` 前缀；`path` SHALL 保持 `/home/*` 简洁风格（如 `/home/profile`、`/home/write`、`/home/admin/users`）。前端动态路由 SHALL 依据 `component` 字段按 `views/{component}.vue` 懒加载对应视图组件。

#### Scenario: 菜单 component 为业务域路径

- **WHEN** 管理员查看个人主页左侧菜单或系统菜单数据
- **THEN** 每个 MENU 菜单项的 component 为业务域路径之一（home/article/comment/system/stats/monitor），无任何 dashboard 前缀

#### Scenario: 动态路由按 component 加载视图

- **WHEN** 用户进入个人主页某菜单对应页面
- **THEN** 前端按 component 字段映射 `views/{component}.vue` 懒加载并渲染对应页面；corresponding 视图缺失时回退到个人资料页

### Requirement: 个人主页动态路由可用性

系统 SHALL 保证登录用户在访问或点击任一 `/home/*` 入口（头像、写文章加号、我的主页/我的关注/我的收藏等）时，`/home` 个人主页动态路由**已注册**；未注册时不得因重复导航短路而静默失败，必须能完成导航并展示对应页面。

#### Scenario: 登录后点击头像直达个人主页

- **WHEN** 已登录用户停留在首页 `/` 并点击顶栏头像
- **THEN** 系统成功导航至个人主页 `/home`（重定向 `/home/profile`）并展示个人资料页，不出现点击无反应

#### Scenario: 登录后点击写文章加号

- **WHEN** 已登录用户停留在首页 `/` 并点击顶栏写文章加号
- **THEN** 系统成功导航至撰写文章页 `/home/write`

#### Scenario: 登录后点击头像下拉菜单项

- **WHEN** 已登录用户展开头像下拉菜单并点击「我的主页 / 我的关注 / 我的收藏」
- **THEN** 系统分别成功导航至 `/home/profile`、`/home/follows`、`/home/favorites`

#### Scenario: 动态路由注册失败降级

- **WHEN** 登录用户触发动态路由注册但菜单拉取接口失败
- **THEN** 系统不得阻断导航或抛出未处理异常，应安全降级（如回退登录页或提示后停留），不产生白屏/无响应

### Requirement: 角色化菜单渲染

系统 SHALL 根据当前登录用户角色渲染不同菜单项：USER/AUTHOR 角色 SHALL 看到用户中心菜单（个人主页、修改密码、文章、草稿、收藏、点赞、回答、关注）；ADMIN 角色 SHALL 额外看到管理菜单（统计、评论管理、用户管理、系统管理）；无权限的菜单项 SHALL 不展示。

#### Scenario: 普通用户菜单

- **WHEN** 普通用户登录后展开个人主页左侧菜单
- **THEN** 仅展示用户中心菜单项，不展示任何管理菜单项

#### Scenario: 管理员菜单

- **WHEN** 管理员登录后展开个人主页左侧菜单
- **THEN** 同时展示用户中心菜单项与管理菜单项

### Requirement: 接口与按钮权限控制

系统 SHALL 对个人主页涉及的接口与按钮进行权限控制：用户 SHALL 仅能访问自己角色允许的接口与操作，越权访问 SHALL 返回业务码 403（无权限），前端 SHALL 隐藏无权限的按钮并提示。

#### Scenario: 越权访问管理接口

- **WHEN** 普通用户直接调用管理员专属接口（如评论管理列表）
- **THEN** 后端返回业务码 403，前端提示无权限，不产生任何数据变更

#### Scenario: 无权限删除按钮隐藏

- **WHEN** 普通用户打开包含评论删除按钮的页面（评论区）
- **THEN** 非本人且无管理员权限的评论删除按钮不显示，点击无效

### Requirement: 单应用统一入口

系统 SHALL 将 admin 与 portal 合并为单一前端应用：公开浏览页面（博客列表、文章详情、登录、注册）与登录后的个人主页用户中心共存于同一应用，由同一路由体系管理，不再需要分别部署两个应用。

#### Scenario: 未登录访问博客首页

- **WHEN** 未登录用户在浏览器打开应用根路径
- **THEN** 展示公开博客列表页（知乎风格顶栏），无需登录

#### Scenario: 已登录访问公开页

- **WHEN** 已登录用户访问应用根路径或博客列表页
- **THEN** 公开页面正常展示，顶栏展示用户头像与下拉菜单，头像菜单可进入个人主页用户中心

### Requirement: 服务器监控菜单入口

系统 SHALL 在 ADMIN 角色的管理侧菜单（运维分组）提供「服务器监控」菜单项，指向服务器监控台页面；仅 ADMIN 角色 SHALL 看到该菜单项，USER/AUTHOR 角色 SHALL 不展示。

#### Scenario: 管理员看到服务器监控入口

- **WHEN** ADMIN 角色登录后展开个人主页管理侧菜单
- **THEN** 运维分组展示「服务器监控」菜单项，点击进入监控台

#### Scenario: 非管理员看不到监控入口

- **WHEN** USER/AUTHOR 角色登录后展开个人主页菜单
- **THEN** 不展示「服务器监控」菜单项，也无法通过 URL 访问监控台