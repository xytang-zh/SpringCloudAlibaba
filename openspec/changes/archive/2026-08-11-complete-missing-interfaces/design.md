## Context

见 proposal.md - Why。前后端接口契约存在三类缺口：① 前端已调用但后端缺失端点（踢下线、统计汇总、文章精选/隐藏）；② 后端已实现但前端未接入（监控告警规则、评论搜索、操作日志归档、头像上传）；③ 用户管理接口鉴权缺失。所有改动均在本仓库既有技术栈内完成（Spring Cloud Alibaba + Vue3 + Naive UI），不引入新依赖。

## Goals / Non-Goals

**Goals**
- 7 个独立任务，文件边界互不重叠，可被拆分为独立 OpenSpec change 并行执行
- 全部改动遵循既有工程约束（构造器注入、RESTful、`R<T>` 响应、ID 全 String、`@SaCheckPermission`）

**Non-Goals**
- 不重构既有实现良好的接口（如文章 CRUD、评论链路）
- 不统一重构 `@SaCheckRole("admin")` 与 `@SaCheckRole("ADMIN")` 的大小写差异（仅新增端点按规范约束）
- 不处理 auth 经网关 401 的既有问题（另案）

## Decisions

### 决策 1：踢下线在 system 服务内直接调用 Sa-Token `StpUtil.kickout`

- **选择**：`UserController` 新增 `POST /users/{id}/kickout`，直接调用 `StpUtil.kickout(userId)`，标注 `@SaCheckPermission("system:user:manage")`。
- **理由**：Sa-Token 会话存于共享 Redis，任意服务调用 `kickout` 均全局生效，无需跨服务 RPC；auth 的 `/auth/kickout` 契约（body `KickoutDTO`）与前端已约定路径不符，不改动 auth。
- **备选**：Dubbo 调 auth 的踢下线——引入不必要的跨服务调用，否决。

### 决策 2：统计汇总跨服务取数经新增 Dubbo 契约

- **选择**：`userCount`/`onlineCount` 由 system 本地计算（`sys_user` 计数 + Sa-Token 在线会话数）；`newArticleCount` 经新增 Dubbo 契约 `ArticleStatsRpcService.getNewArticleCount(start)` 调 blog 服务取 `t_article` 新增数。
- **理由**：数据按"专库专用"隔离，system 无权直连 blog 库；blog 当前为纯 consumer，暴露一个只读统计 provider 是合理扩展（在 `spring-cloud-common-dubbo` 增契约，blog 实现 `@DubboService`，system `@DubboReference` 消费），与既有 `SocialRpcService` 模式一致。
- **备选**：前端改调 blog 的 `/articles/stats`——破坏已约定的 `/api/system/stats/summary` 契约，否决；system 直连 blog 库——违反专库专用，否决。

### 决策 3：文章精选/隐藏采用 `t_article` 新增字段

- **选择**：`t_article` 新增 `is_featured`（TINYINT，0/1）与 `is_hidden`（TINYINT，0/1）两列（幂等 ALTER 脚本）；`POST /articles/{id}/feature`、`POST /articles/{id}/hide` 为开关语义（幂等 toggle）；公开列表/详情/老搜索排除 `is_hidden=1`；作者"我的文章"保留隐藏文章并标记。
- **理由**：与 `status`（草稿/发布）语义正交，避免把运营状态塞进发布状态机；VO 增加 `featured`/`hidden` 布尔字段。
- **备选**：复用 `status` 新枚举值——混淆发布与运营状态，回滚困难，否决。

### 决策 4：前端接入类任务纯前端，复用既有 API

监控告警规则 UI（`Monitor.vue`）、评论搜索 UI（`Search.vue`）、操作日志归档页（新增 `log.ts` + `OperationLog.vue` + 菜单 SQL）、头像上传（`Profile.vue` + `UserUpdateDTO.avatar`）均复用已实现后端接口，不新增后端端点。

## Risks / Trade-offs

- [数据统计 `onlineCount` 口径] → Sa-Token 在线会话统计依赖会话存储策略，实现时以 `StpUtil.searchTokenValue` 或 Redis 会话键计数为准，口径在单测中固定
- [blog 由纯 consumer 增加 provider] → 与 `spring-cloud-services/CLAUDE.md` "blog 不再暴露 provider" 的既有表述冲突，属需求驱动的合理扩展，需在实现时同步更新该文档
- [文章 `is_hidden` 影响既有公开查询] → 必须同步过滤 `ArticleService.page` 与 ES 同步，避免隐藏文章残留索引；ES 端需将隐藏文章从索引移除或在查询端过滤
- [踢下线误踢] → 仅管理员可操作，且 `kickout` 幂等（重复踢无副作用）

## Migration Plan

1. 先执行 `t_article` 幂等 ALTER（`script/sql/mysql/`），再发布 blog 服务（加字段向后兼容）
2. 依任务独立部署：后端端点（system/blog）→ 前端页面；无破坏性变更，可随时回滚单任务
3. 菜单 SQL（操作日志归档页）幂等 `ON DUPLICATE KEY UPDATE`，重放安全

## Open Questions

- 精选文章是否需要在公开列表"最热"排序中加权？——当前不调整排序算法，仅做标记展示，后续可单独演进
- 操作日志归档页是否同时展示归档任务状态？——当前仅做冷表查询，归档任务状态展示另案