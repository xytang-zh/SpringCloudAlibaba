## MODIFIED Requirements

### Requirement: 登录后统一跳转 home

系统 SHALL 在用户登录成功后统一跳转到 `/home` 用户中心页面，无论用户角色（USER/AUTHOR/ADMIN）如何；未登录用户访问 `/home` 或任何受保护页面 SHALL 重定向到登录页，登录成功后返回原目标页面。

#### Scenario: 普通用户登录进入 home

- **WHEN** 刚注册的普通用户（USER 角色）通过账号密码登录成功
- **THEN** 系统跳转到 `/home` 页面，展示用户中心布局与菜单

#### Scenario: 管理员登录进入 home

- **WHEN** 管理员（ADMIN 角色）登录成功
- **THEN** 系统跳转到 `/home` 页面，同时展示用户中心菜单与管理菜单

#### Scenario: 未登录访问 home

- **WHEN** 未登录用户直接访问 `/home` URL
- **THEN** 系统重定向到登录页，登录成功后返回 `/home`

### Requirement: 角色化菜单渲染

系统 SHALL 根据当前登录用户角色渲染不同菜单项：USER/AUTHOR 角色 SHALL 看到用户中心菜单（个人资料、修改密码、我的文章、草稿箱、撰写文章、我的收藏、我的点赞、我的评论、我的关注、浏览历史）；ADMIN 角色 SHALL 额外看到管理菜单（用户管理、文章管理、评论管理）与运维菜单（数据统计、服务器监控）；菜单类型以字符串枚举（DIRECTORY/MENU/BUTTON）表达，DIRECTORY 目录仅作分组不跳转，MENU 菜单才跳转对应 `/home/*` 路由；无权限的菜单项 SHALL 不展示。

#### Scenario: 普通用户菜单

- **WHEN** 普通用户登录后展开 `/home` 左侧菜单
- **THEN** 仅展示用户中心菜单项，不展示任何管理/运维菜单项

#### Scenario: 管理员菜单

- **WHEN** 管理员登录后展开 `/home` 左侧菜单
- **THEN** 同时展示用户中心菜单项、管理菜单项与运维菜单项

#### Scenario: 目录仅分组不跳转

- **WHEN** 用户点击左侧菜单中 DIRECTORY 类型的目录节点
- **THEN** 不产生路由跳转，仅展开/收起其下子菜单

#### Scenario: 菜单跳转

- **WHEN** 用户点击 MENU 类型的菜单项
- **THEN** 跳转到对应 `/home/*` 路由并展示页面

### Requirement: 单应用统一入口

系统 SHALL 将 admin 与 portal 合并为单一前端应用：公开浏览页面（博客列表、文章详情、登录、注册）与登录后的 home 用户中心共存于同一应用，由同一路由体系管理，不再需要分别部署两个应用。

#### Scenario: 未登录访问博客首页

- **WHEN** 未登录用户在浏览器打开应用根路径
- **THEN** 展示公开博客列表页（CSDN 风格顶栏 + 单栏内容），无需登录

#### Scenario: 已登录访问公开页

- **WHEN** 已登录用户访问应用根路径或博客列表页
- **THEN** 公开页面正常展示，顶栏展示用户头像，点击头像进入 `/home` 用户中心