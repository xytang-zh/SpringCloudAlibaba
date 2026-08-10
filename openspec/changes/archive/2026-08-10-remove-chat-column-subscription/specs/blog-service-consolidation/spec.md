## MODIFIED Requirements

### Requirement: RPC 契约收敛

系统 SHALL 移除 article 与 comment 之间的双向 Dubbo 调用（`ArticleRpcService.existsById`、`CommentRpcService.countByArticleId`），其能力由 blog 服务内部本地实现；`spring-cloud-common-dubbo` SHALL 保留 `UserRpcService`（blog 作为 consumer 经 Dubbo 调 system 获取用户信息）。

#### Scenario: 合并后无跨服务文章校验

- **WHEN** 用户对一篇不存在的文章发表评论
- **THEN** blog 服务本地校验文章不存在并返回业务错误，不依赖任何跨服务 RPC

#### Scenario: 评论数不再经 RPC 聚合

- **WHEN** 用户请求文章详情
- **THEN** 评论数来自 Redis/MySQL 本地读取，不发起对 comment 服务的 RPC 调用

#### Scenario: 用户信息 RPC 保留

- **WHEN** blog 服务展示文章作者信息
- **THEN** 经 `UserRpcService` 从 system 获取用户名/头像，调用正常

### Requirement: 网关路由与端口

网关 SHALL 将 `/api/articles/**`、`/api/comments/**` 转发至 `spring-cloud-blog`，并承载 `/api/blog/**` 前缀路由；blog 服务端口分配为 HTTP 8093 / Dubbo 20893 / XXL-JOB 执行器 10011。

#### Scenario: 文章评论接口经网关可用

- **WHEN** 前端请求 `GET /api/articles?page=1` 与 `GET /api/comments?page=1`
- **THEN** 网关分别转发至 blog 服务，返回 `R<T>` 分页结果

#### Scenario: 网关路由指向合并后服务

- **WHEN** 查看 `spring-cloud-gateway.yaml` 路由表
- **THEN** `/api/articles/**`、`/api/comments/**`、`/api/blog/**` 的转发目标均为 `lb://spring-cloud-blog`，无指向已删除服务的路由