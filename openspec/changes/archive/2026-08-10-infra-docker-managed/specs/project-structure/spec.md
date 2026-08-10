## MODIFIED Requirements

### Requirement: 服务职责边界

每个服务 SHALL 拥有唯一的职责边界，博客域能力按以下分配，不得跨域实现，且数据库归属与模块一一对应：

- `spring-cloud-blog`：博客业务域（文章 CRUD、标签、Markdown 渲染、点赞/收藏/阅读量、评论/嵌套回复/审核、私信/WebSocket、关注/站内消息），MySQL `spring-cloud-blog` 库存文章/互动/关注/消息/私信，PostgreSQL `spring-cloud-blog` 库存评论，MongoDB `spring-cloud-blog` 库存文章草稿与浏览历史
- `spring-cloud-system`：平台能力（RBAC 用户/角色/菜单/权限、服务器监控、操作日志归档），MySQL `spring-cloud-system` 库存 system_user/system_role/system_menu/system_role_menu/system_monitor_*/system_operation_log_*，MongoDB `spring-cloud-common` 库承载操作日志（system 归档消费）
- `spring-cloud-auth`：注册/登录/登出/Token 刷新/验证码（复用 `spring-cloud-system` 库的 system_user/system_role），MongoDB `spring-cloud-common` 库承载行为埋点（就近写入）
- `spring-cloud-gateway`：路由、鉴权、CORS、TraceId 透传，无数据库

#### Scenario: 博客域能力归属

- **WHEN** 检查文章发布、评论、私信、登录、权限功能所在的实现服务
- **THEN** 文章/评论/私信/关注/消息均归属 blog、登录认证归属 auth（复用 system 库用户表）、RBAC/监控/日志归档归属 system、请求入口归属 gateway，无跨域重复实现

#### Scenario: 数据库与本模块对齐

- **WHEN** 检查各服务 Nacos 数据源配置
- **THEN** auth/system 连接 `spring-cloud-system` 库，blog 连接 MySQL `spring-cloud-blog` 与 PostgreSQL `spring-cloud-blog`（评论源），Mongo 连接 `spring-cloud-common`（auth/system 日志）或 `spring-cloud-blog`（blog 草稿/浏览历史），无服务连接不属于本模块的库

#### Scenario: 已删除服务职责不存在

- **WHEN** 在仓库中检索 monitor/message/search/file/log/portal/job 独立服务模块
- **THEN** 不存在对应的业务服务模块；监控职责并入 system，全文检索/定时任务并入 blog