## MODIFIED Requirements

### Requirement: 后端服务拆分结构

后端聚合工程 SHALL 为 2 个业务服务（`spring-cloud-system`、`spring-cloud-blog`）+ 1 个网关（`spring-cloud-gateway`）+ 1 个认证中心（`spring-cloud-auth`）；`spring-cloud-blog` 由原 `spring-cloud-article`（HTTP 8093）与 `spring-cloud-comment`（HTTP 8094）合并而来。SHALL 删除全部 7 个空壳服务（`spring-cloud-monitor`、`spring-cloud-message`、`spring-cloud-search`、`spring-cloud-file`、`spring-cloud-log`、`spring-cloud-portal`、`spring-cloud-job`），SHALL 删除整个 `spring-cloud-starters` 聚合；公共层 SHALL 为 8 个子模块（`core`/`web`/`mybatis`/`redis`/`satoken`/`dubbo`/`mongo`/`xxljob`），其中 `core`/`web`/`mybatis`/`redis`/`satoken`/`dubbo` 为精简保留模块，`mongo`/`xxljob` 为后续并入的保留模块（分别承载 MongoDB 自动装配与 XXL-JOB 执行器装配）；其余候选子模块（`cache`/`datasource`/`es`/`log`/`mq`/`netty`/`redisson`/`security`/`swagger`）SHALL 删除或并入保留模块；被删除服务的端口 SHALL 从端口分配总表中移除。

#### Scenario: 服务清单与端口

- **WHEN** 查看 `spring-cloud-services/pom.xml` 的 `<modules>` 与端口分配总表
- **THEN** 存在 `spring-cloud-system`（HTTP 8082）、`spring-cloud-blog`（HTTP 8093）；不存在 `spring-cloud-article`/`spring-cloud-comment`（及端口 8094/20894/10012）与 monitor(8083)/message(8086)/search(8087)/file(8088)/log(8089)/portal(8090)/job(8091) 及其对应端口

#### Scenario: 公共模块与 Starter 精简

- **WHEN** 检查 `spring-cloud-common` 聚合与父 POM 的 `<modules>`
- **THEN** `spring-cloud-common` 含 `core`/`web`/`mybatis`/`redis`/`satoken`/`dubbo`/`mongo`/`xxljob` 8 个子模块；`spring-cloud-starters` 聚合不存在于父 POM `<modules>`；已删除的 common 子模块不在任何聚合 POM 中

#### Scenario: 服务目录结构合规

- **WHEN** 检查任一保留业务服务目录
- **THEN** 其存在 `pom.xml`、`src/main/java/com/xytang/{服务名}/`（含启动类）、`src/main/resources/application.yml` 与 `application-dev.yml`，且 POM 声明父 POM 为 `com.xytang:spring-cloud-alibaba:1.0-SNAPSHOT`

### Requirement: 模块新增/修改/删除清单

本变更 SHALL 提供并执行一份模块变更清单，明确每个模块的状态（新增/修改/删除/保留），且 SHALL 满足以下规则：

- 删除：7 个空壳业务服务（`spring-cloud-monitor`/`spring-cloud-message`/`spring-cloud-search`/`spring-cloud-file`/`spring-cloud-log`/`spring-cloud-portal`/`spring-cloud-job`）、整个 `spring-cloud-starters` 聚合、9 个 common 候选子模块（`cache`/`datasource`/`es`/`log`/`mq`/`netty`/`redisson`/`security`/`swagger`）
- 修改：`spring-cloud-common-web`（纳入 `@OperationLog` 切面与 springdoc/Knife4j 配置）、`spring-cloud-common-mybatis`（纳入 dynamic-datasource 配置）、`spring-cloud-common-redis`（纳入 `@DistributedLock` 切面与 Caffeine 配置）、`spring-cloud-auth`（移除 MQ 登录日志）、gateway/auth/system/blog 的 POM 依赖、`spring-cloud-services` 聚合（2 个业务服务：system/blog）、`spring-cloud-common` 聚合（8 个子模块）、父 POM（移除 starters 模块）、仓库根与聚合层 CLAUDE.md
- 保留：`spring-cloud-gateway`、`spring-cloud-auth`、`spring-cloud-system`、`spring-cloud-blog`、`spring-cloud-common-core`/`web`/`mybatis`/`redis`/`satoken`/`dubbo`/`mongo`/`xxljob`

#### Scenario: 变更清单可验证

- **WHEN** 对照变更清单检查仓库目录与聚合 POM
- **THEN** 保留的 4 个服务（gateway/auth/system/blog）与 8 个 common 子模块存在且已纳入聚合；已删除的 7 个服务、1 个 Starter 聚合、9 个 common 子模块不在任何聚合 POM 中，目录与配置文件同步移除；无清单外的模块被删除