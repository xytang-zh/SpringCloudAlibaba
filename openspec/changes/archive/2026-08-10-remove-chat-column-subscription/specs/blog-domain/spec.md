## REMOVED Requirements

### Requirement: RSS 订阅

**Reason**: 订阅能力整体移除，RSS 2.0 订阅源（代码中从未实现）随规格一并删除，避免未使用的能力残留。

**Migration**: 删除规格中 RSS 订阅需求；代码中无 RSS 实现，无需代码改动。

### Requirement: 专栏管理

**Reason**: 专栏（用户自定义博客分类）能力整体移除，学习项目不需要专栏层级的组织能力。

**Migration**: 删除 blog 服务 `ColumnController`/`ColumnService`/`ColumnServiceImpl`/`Column`/`ColumnCreateDTO`/`ColumnVO`/`ColumnMapper`，删除 `blog_column` 表定义与专栏种子数据；文章不再关联专栏。

## MODIFIED Requirements

### Requirement: 关注关系

系统 SHALL 支持用户间关注与粉丝关系：用户 SHALL 能关注/取消关注其他用户（幂等）；SHALL 提供我关注的人、关注我的人两个列表查询接口；关注/粉丝数 SHALL 同步更新。用户订阅专栏不在本能力域内。

#### Scenario: 关注与取关

- **WHEN** 用户对另一用户执行关注，随后再次执行
- **THEN** 第一次关注成功，第二次取消关注（幂等），关注/粉丝数同步更新

#### Scenario: 关注列表查询

- **WHEN** 登录用户查询我关注的人
- **THEN** 返回该用户关注的全部用户列表（含昵称、头像、简介）