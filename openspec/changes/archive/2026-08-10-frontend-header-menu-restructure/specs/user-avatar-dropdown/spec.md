## MODIFIED Requirements

### Requirement: 退出登录

系统 SHALL 在用户点击「退出」菜单项时调用登出接口清理本地登录态，并整页刷新返回博客首页（`window.location.href = '/'`，而非仅 SPA 路由跳转）；登出后顶栏 SHALL 展示「登录」按钮。

#### Scenario: 退出登录整页刷新

- **WHEN** 用户点击「退出」菜单项
- **THEN** 清理登录态并整页刷新回博客首页，顶栏恢复为「登录」按钮，页面状态（如角色菜单、用户信息）全部重置