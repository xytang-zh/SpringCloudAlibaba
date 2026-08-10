## MODIFIED Requirements

### Requirement: 博客服务模块结构

系统 SHALL 将 `spring-cloud-article`（HTTP 8093）与 `spring-cloud-comment`（HTTP 8094）合并为单一服务 `spring-cloud-blog`（HTTP 8093 / Dubbo 20893 / XXL-JOB 10011），删除原两个服务模块；`spring-cloud-blog` SHALL 以 `com.xytang.blog` 为顶级包，按技术分层（config / controller / service(+impl) / mapper / entity / dto / vo / es / job / rpc / ws / exception）直接平铺承载原文章与评论代码，不再划分 `article` / `comment` 子包，加入 `spring-cloud-services` 聚合 POM。

#### Scenario: 合并后服务清单

- **WHEN** 查看 `spring-cloud-services/pom.xml` 的 `<modules>` 与端口分配表
- **THEN** 存在 `spring-cloud-system`（8082）、`spring-cloud-blog`（8093）；不存在 `spring-cloud-article`、`spring-cloud-comment` 及其端口 8094/20894/10012

#### Scenario: 博客服务可启动

- **WHEN** 以 dev profile 启动 `spring-cloud-blog`
- **THEN** 服务注册到 Nacos（`sca-dev` 命名空间），HTTP 8093 健康检查通过，文章与评论相关接口可用

#### Scenario: 包结构按技术分层平铺

- **WHEN** 检查 `spring-cloud-blog` 的 `src/main/java/com/xytang/blog/` 目录
- **THEN** 不存在 `article` / `comment` 子包目录；controller/service/mapper/entity 等技术分层目录直接位于 `com.xytang.blog` 下，原文章与评论类（如 ArticleController、CommentController）平铺于相应分层目录中