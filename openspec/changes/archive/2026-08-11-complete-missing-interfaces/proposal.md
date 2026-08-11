## Why

全站前后端接口梳理发现：一部分前端页面已声明并调用、但后端 Controller 缺失对应端点的接口（踢下线、数据统计汇总、文章精选/隐藏），另一部分后端已完整实现、但前端页面未接入的能力（监控告警规则管理、评论搜索、操作日志归档查询、个人资料头像）。这些缺口导致页面按钮点击必失败（如用户管理踢下线）或统计面板数据恒为 0，需要一次性补齐，使前后端契约收敛到一致。

## What Changes

- **后端补齐缺失端点**：
  - `POST /api/system/users/{id}/kickout`：管理员踢用户下线（复用 Sa-Token shared Redis 的 `StpUtil.kickout`）
  - `GET /api/system/stats/summary`：数据统计汇总（用户数/在线数/新增文章数），新增 StatsController + StatsService
  - `POST /api/article/articles/{id}/feature`、`POST /api/article/articles/{id}/hide`：文章精选/隐藏（`t_article` 新增 `is_featured`/`is_hidden` 字段）
- **后端接口鉴权补全**：`UserController` 管理端点为空鉴权（仅 `unlock` 有 `@SaCheckPermission`），需为分页/新增/修改/重置密码/删除等全部补 `@SaCheckPermission("system:user:manage")`
- **前端接入既有能力**：
  - `Monitor.vue` 补告警规则管理（列表/新增/编辑/删除，后端 `monitor/alert-rules` 已实现）
  - `Search.vue` 补评论搜索 Tab（后端 `/api/comments/search` 已实现）
  - 新增操作日志归档查询页面（后端 `/api/system/operation-logs/archived` 已实现）
  - `Profile.vue` 头像上传接入文件服务（`POST /api/system/files/upload` 已实现，`UserUpdateDTO` 需含 `avatar`）

## Capabilities

### New Capabilities

- `user-management-completion`: 系统用户管理补齐——踢下线端点 + 全量接口鉴权（RBAC）
- `stats-summary`: 数据统计汇总——`GET /api/system/stats/summary` 后端 + Stats 页面真实数据接入
- `article-moderation`: 文章运营——精选/隐藏端点（含 `t_article` 字段扩展）+ 作者侧操作入口
- `monitor-alert-rule-ui`: 监控告警规则管理前端 UI（后端接口已就绪）
- `comment-search-ui`: 评论全文搜索前端接入（后端接口已就绪）
- `operation-log-archive-ui`: 操作日志归档冷表查询页面（后端接口已就绪）
- `profile-avatar`: 个人资料头像上传与展示完善

### Modified Capabilities

- （无既有 spec 的 Requirement 行为变更）

## Impact

- **后端模块**：
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/`：`controller/UserController.java`、新增 `monitor/StatsController.java` 与 `service/stats/*`、`dto/UserUpdateDTO.java`
  - `spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/`：`controller/ArticleController.java`、`service/impl/ArticleServiceImpl.java`、`entity/Article.java`、`vo/ArticleVO.java`
- **数据库**：`script/sql/mysql/` 中 `t_article` 表新增 `is_featured`/`is_hidden` 两列（幂等 ALTER）
- **前端模块**：
  - `vue-web-ui/src/views/system/UserList.vue`（踢下线验证）
  - `vue-web-ui/src/views/stats/Stats.vue`（真实数据替换 0 占位）
  - `vue-web-ui/src/views/article/MyArticles.vue`（精选/隐藏操作入口）
  - `vue-web-ui/src/views/monitor/Monitor.vue`（告警规则管理 Tab）
  - `vue-web-ui/src/views/Search.vue`（评论搜索 Tab）
  - `vue-web-ui/src/views/` 新增 `OperationLog.vue` + `packages/api/src/services/log.ts` + 菜单 SQL
  - `vue-web-ui/src/views/home/Profile.vue`（头像上传）
- **API 契约**：`packages/api/src/services/user.ts`（取消 `kickOffline`/`getStatsSummary` 的"约定先行"注释）、`article.ts`（`featureArticle`/`hideArticle` 待前端停止调用后保留或删除）

## Non-goals

- 不实现 OAuth2 / SSO 模式二之外的完整授权流程（仅保留既有预埋）
- 不新增企业级模块（部门/岗位/字典/参数等，已移出职责边界）
- 不引入新的第三方依赖版本；全部复用父 POM 已声明依赖
- 不处理 auth 服务经网关注销/me 401 的既有问题（另案规划）
- 不做前端多应用拆分与部署改造