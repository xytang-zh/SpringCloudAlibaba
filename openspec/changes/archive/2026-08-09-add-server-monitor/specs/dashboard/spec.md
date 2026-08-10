## ADDED Requirements

### Requirement: 服务器监控菜单入口

系统 SHALL 在 ADMIN 角色的管理侧菜单（运维分组）提供「服务器监控」菜单项，指向服务器监控台页面；仅 ADMIN 角色 SHALL 看到该菜单项，USER/AUTHOR 角色 SHALL 不展示。

#### Scenario: 管理员看到服务器监控入口

- **WHEN** ADMIN 角色登录后展开 dashboard 管理侧菜单
- **THEN** 运维分组展示「服务器监控」菜单项，点击进入监控台

#### Scenario: 非管理员看不到监控入口

- **WHEN** USER/AUTHOR 角色登录后展开 dashboard 菜单
- **THEN** 不展示「服务器监控」菜单项，也无法通过 URL 访问监控台