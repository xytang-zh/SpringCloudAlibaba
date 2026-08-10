## REMOVED Requirements

### Requirement: 专栏管理

**Reason**: 专栏能力整体移除，用户中心不再提供专栏创建/编辑/删除与管理页面。

**Migration**: 删除 `dashboard/Columns.vue`、`ColumnCard.vue` 及专栏管理菜单项；`dashboard/Write.vue` 移除选专栏下拉；删除 `blog_column` 表定义。

## RENAMED Requirements

### Requirement: 关注与订阅

**FROM**: 关注与订阅
**TO**: 关注与粉丝

## MODIFIED Requirements

### Requirement: 关注与粉丝

系统 SHALL 在首页提供关注入口，支持用户关注/取消关注其他用户，并在"关注"页面通过 Tab 切换展示"我关注的人"、"关注我的人"两个列表；关注关系 SHALL 幂等（重复关注为取消）。用户订阅专栏不在本能力域内。

#### Scenario: 我关注的人

- **WHEN** 登录用户进入"关注"页面的"我关注的人"标签
- **THEN** 返回该用户关注的全部用户列表，含昵称、头像与简介

#### Scenario: 关注我的人

- **WHEN** 登录用户进入"关注"页面的"关注我的人"标签
- **THEN** 返回关注该用户的全部用户列表