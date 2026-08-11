## Purpose

定义菜单数据模型与菜单类型枚举规范：菜单类型以字符串枚举（DIRECTORY=目录 / MENU=菜单 / BUTTON=按钮权限点）表达，目录仅作分组展示不承载跳转，菜单才承载路由跳转；菜单仅归属登录后个人主页一个作用域，无公开菜单。

## ADDED Requirements

### Requirement: 菜单类型字符串枚举

系统 SHALL 以字符串枚举表达菜单类型，取值仅 `DIRECTORY`（目录）、`MENU`（菜单）、`BUTTON`（按钮权限点）三种；系统 SHALL 废弃数字类型取值（1/2/3），前端与后端 SHALL 统一按枚举消费。

#### Scenario: 菜单类型枚举

- **WHEN** 查询菜单树或菜单列表
- **THEN** 每个菜单节点的类型字段返回字符串枚举（DIRECTORY/MENU/BUTTON），不再返回数字

#### Scenario: 非法类型拒绝

- **WHEN** 菜单数据中出现 DIRECTORY/MENU/BUTTON 之外的取值
- **THEN** 系统 SHALL 拒绝该数据或将其视为非法，不参与渲染与路由

### Requirement: 目录不承载跳转

系统 SHALL 将类型为 DIRECTORY 的菜单作为纯分组节点：点击不触发任何页面跳转或路由变化，仅用于组织其下 MENU 菜单的可视分组；仅类型为 MENU 的菜单 SHALL 承载路由跳转。

#### Scenario: 点击目录

- **WHEN** 用户点击左侧菜单中的 DIRECTORY 目录节点
- **THEN** 不产生路由跳转，仅展开/收起其下子菜单

#### Scenario: 点击菜单

- **WHEN** 用户点击类型为 MENU 的菜单项
- **THEN** 跳转到该菜单配置的路由路径

### Requirement: 菜单单一作用域

系统 SHALL 仅保留登录后个人主页一种菜单作用域，SHALL 移除首页公开菜单与作用域字段（menu_scope）；所有菜单经当前用户角色过滤后返回，游客不获取任何菜单数据。

#### Scenario: 无公开菜单接口

- **WHEN** 游客（未登录）请求菜单数据
- **THEN** 系统不再提供公开菜单接口，菜单数据仅在登录后按角色返回

#### Scenario: 登录后获取菜单

- **WHEN** 已登录用户请求个人主页菜单
- **THEN** 返回按角色过滤的菜单树（含 DIRECTORY 分组与 MENU 叶子），不含 BUTTON 权限点

### Requirement: BUTTON 权限点保留

系统 SHALL 保留类型为 BUTTON 的菜单项作为按钮权限点（perms），用于接口级权限校验；BUTTON 节点 SHALL 不参与菜单渲染与路由注册。

#### Scenario: 保留权限校验

- **WHEN** 用户执行需要权限的操作（如审核）
- **THEN** 后端按用户角色关联的 BUTTON 权限点校验，无权限返回业务码 403

#### Scenario: 按钮不渲染为菜单

- **WHEN** 前端渲染个人主页菜单树
- **THEN** BUTTON 类型节点不展示为菜单项，也不注册为路由