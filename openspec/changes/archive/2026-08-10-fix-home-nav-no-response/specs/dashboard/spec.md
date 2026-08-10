## Purpose

本 delta 修复「登录后个人主页（`/home`）动态路由注册时机」缺陷：动态路由必须保证在登录用户点击任一 `/home/*` 入口前已注册，避免因 vue-router 重复导航短路导致跳转静默失败。

## ADDED Requirements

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

## MODIFIED Requirements

### Requirement: 登录后统一跳转 dashboard

系统 SHALL 在用户登录成功后统一跳转到 `/home` 个人主页页面（内部重定向 `/home/profile`），无论用户角色（USER/AUTHOR/ADMIN）如何；未登录用户访问 `/home` 或任何受保护页面 SHALL 重定向到登录页，登录成功后返回原目标页面。

#### Scenario: 普通用户登录进入个人主页

- **WHEN** 刚注册的普通用户（USER 角色）通过账号密码登录成功
- **THEN** 系统跳转到 `/home` 页面，展示用户中心布局与菜单

#### Scenario: 管理员登录进入个人主页

- **WHEN** 管理员（ADMIN 角色）登录成功
- **THEN** 系统跳转到 `/home` 页面，同时展示用户中心菜单与管理菜单

#### Scenario: 未登录访问个人主页

- **WHEN** 未登录用户直接访问 `/home` URL
- **THEN** 系统重定向到登录页，登录成功后返回 `/home`