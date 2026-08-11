# 实施任务

> 以下 7 个分组为**互相独立的任务**，文件边界互不重叠，可分别拆分为独立 OpenSpec change 并行执行。每个分组内部按依赖顺序勾选。

## 1. 用户管理补齐（specs/user-management-completion）

- [x] 1.1 `UserController` 新增 `POST /users/{id}/kickout`：标注 `@SaCheckPermission("system:user:manage")`，服务层调用 `StpUtil.kickout(userId)`，返回 `R<Void>`
- [x] 1.2 `UserController` 为分页/详情/新增/修改/重置密码/启用禁用/删除等全部管理端点补 `@SaCheckPermission("system:user:manage")`（`unlock` 已具备，保持）
- [x] 1.3 前端 `packages/api/src/services/user.ts` 移除 `kickOffline` 上方 "接口约定先行" 注释，验证 `views/system/UserList.vue` 踢下线按钮后端可用

## 2. 数据统计汇总（specs/stats-summary）

- [x] 2.1 `spring-cloud-common-dubbo` 新增契约 `ArticleStatsRpcService.getNewArticleCount(LocalDateTime start)`（含 DTO 暂用基础类型）
- [x] 2.2 blog 服务新增 `ArticleStatsRpcProvider`（`@DubboService`），按 `publish_time >= start` 且未删除统计 `t_article` 新增数
- [x] 2.3 system 服务新增 `StatsController` + `StatsService`：`GET /stats/summary?range=today|7d|30d` 返回 `userCount`（`sys_user` 计数）、`onlineCount`（Sa-Token 在线会话）、`newArticleCount`（Dubbo 调 blog），标注 `@SaCheckPermission("system:user:manage")`
- [x] 2.4 前端 `views/stats/Stats.vue` 移除 0 占位，接入 `getStatsSummary` 真实数据，时间范围切换重查

## 3. 文章精选/隐藏（specs/article-moderation）

- [x] 3.1 `script/sql/mysql/` 新增幂等 ALTER：`t_article` 增加 `is_featured TINYINT DEFAULT 0`、`is_hidden TINYINT DEFAULT 0`
- [x] 3.2 `Article` 实体与 `ArticleVO` 增加 `featured`/`hidden` 布尔字段（`@Schema` 注释）
- [x] 3.3 `ArticleController` 新增 `POST /articles/{id}/feature`、`POST /articles/{id}/hide`（`@SaCheckLogin`，服务层校验作者本人或管理员）
- [x] 3.4 `ArticleService`：公开列表/详情/我的文章查询隔离 `is_hidden`（公开查询排除隐藏，作者列表保留并标记）；详情返回 `featured` 标记
- [x] 3.5 ES 侧：`ArticleEsSyncService` 同步时对隐藏文章从索引移除或过滤，保证隐藏文章不出现在搜索结果
- [x] 3.6 前端 `views/article/MyArticles.vue` 增加精选/隐藏操作按钮（作者/管理员可见），调用 `featureArticle`/`hideArticle`

## 4. 监控告警规则管理 UI（specs/monitor-alert-rule-ui）

- [x] 4.1 `views/monitor/Monitor.vue` 增加"告警规则"Tab，展示规则列表（复用 `monitor.ts` 的 `listAlertRules`）
- [x] 4.2 补齐新增/编辑/删除/启停交互（`createAlertRule`/`updateAlertRule`/`deleteAlertRule`），操作后刷新列表

## 5. 评论搜索接入（specs/comment-search-ui）

- [x] 5.1 `views/Search.vue` 增加"文章 / 评论"切换能力，评论 Tab 调用 `searchComments` 并分页
- [x] 5.2 评论结果渲染：内容高亮片段先 XSS 转义再渲染高亮，展示所属文章标题并支持点击跳转详情；无命中空态

## 6. 操作日志归档查询（specs/operation-log-archive-ui）

- [x] 6.1 新增 `packages/api/src/services/log.ts`：`pageArchivedLogs(month, page, size)` 调 `GET /api/system/operation-logs/archived`
- [x] 6.2 新增 `views/monitor/OperationLog.vue`（或复用管理员视图）：月份选择 + 分页表格展示操作人/模块/动作/请求摘要/结果/耗时/IP/时间
- [x] 6.3 菜单 SQL（`script/sql/mysql/` 幂等）为 ADMIN/super_admin 增加"操作日志"菜单项，关联新页面组件

## 7. 个人资料头像完善（specs/profile-avatar）

- [x] 7.1 `UserUpdateDTO` 增加 `avatar` 字段（`@Size(max=512)`），`UserServiceImpl.update` 支持持久化头像
- [x] 7.2 前端 `views/home/Profile.vue` 接入头像上传：调 `uploadImage` 上传文件、回填预览、随资料保存提交 `avatar`
- [x] 7.3 验证个人主页/顶栏/作者信息展示新头像（`UserVO.avatar` 链路已具备）