## Why

本项目是学习向项目，核心读者是学习者。配置文件（各服务 `application.yml`、Nacos 配置快照 SQL、`docker-compose.yml`、`.env`、父 POM、前端构建配置）与配置消费端代码，必须让读者能回答「这个配置在哪生效、被谁消费？」与「这个 `${}` 占位符解析到哪个值？」。按 `todolist/05` §7.4「配置与占位符注释规范」深化注释，让学习者能追溯每个配置项的生效链路。

## What Changes

本变更覆盖 4 个并行子任务（todolist 06-09），全部为纯注释/模板变更，**不改变任何配置值/端口/挂载/依赖**：

### 子任务 06：网关认证与父 POM

- `spring-cloud-gateway/src/main/resources/application.yml`、`spring-cloud-auth/src/main/resources/application.yml`：关键配置项补「生效链路」注释（`server.port`、`spring.config.import` 三条、`spring.cloud.nacos.*` 全部 `${}`、网关 routes 等）
- 父 POM `spring-cloud-alibaba/pom.xml`：`<properties>` 各版本属性补「消费方」（被哪个 BOM/依赖消费）
- 消费端 `SuperAdminProperties.java` / `PasswordEncoderConfig.java`：补配置来源 Javadoc（prefix / 来源 dataId / key 树 / `@RefreshScope` 生效）

### 子任务 07：业务服务与 Nacos

- `spring-cloud-{system,article,comment}/src/main/resources/application.yml`：全部 `${}` 与关键配置项补「生效链路」注释（仅 system 含 `config.encode: UTF-8`）
- `script/sql/mysql/03-nacos-config.sql`：11 个 dataId 前注释标注「消费方 + 作用层」（共享/服务级/环境级）
- 消费端 `HotWeightProperties.java` / `EsIndexInitializer.java`（article+comment）/ `XxlJobProperties.java`：补配置来源注释（`${blog.hot.*}`、`${app.es.full-sync-on-start:true}`、`xxl.job.*` key 树）

### 子任务 08：Docker 基础设施

- `script/docker/docker-compose.yml`：各服务关键环境变量补「注入到哪个容器 + 被谁消费」注释
- `script/docker/.env`：各变量补「注入到 compose 的哪个 `${}` + 对应服务/消费方」注释，并标注后端读取同值的变量

### 子任务 09：前端与构建

- `vue-web-ui/vite.config.ts`：plugins / `server.proxy['/api']` / `resolve.alias['@']` 补「生效链路」注释
- `vue-web-ui/packages/api/src/request.ts`：`import.meta.env.VITE_API_BASE_URL` 注明 env 来源与默认值行为
- `vue-web-ui/packages/api/src/env.d.ts`：环境变量声明注释（与 `.env.example` 对齐）
- **新增** `vue-web-ui/.env.example`：模板文件，每个变量带含义注释（可被 git 跟踪）

## Capabilities

### New Capabilities

无（纯注释/模板变更，不引入新能力）。

### Modified Capabilities

无（不改变既有 spec 需求；所有子任务均不触碰行为契约，采用 `skip_specs: true`）。

## Non-goals

- 不修改任何配置值、端口、镜像版本、卷挂载、初始化脚本、依赖版本
- 不修改 `.env` 中的实际凭据值
- 不重构配置结构或引入编排抽象
- 不处理 `todolist/05` 的 §7.4 规范并入根 CLAUDE.md（由 05 任务自行收尾）

## Impact

- **受影响文件（后端）**：gateway/auth + system/article/comment 的 `application.yml`、父 POM `spring-cloud-alibaba/pom.xml`、`script/sql/mysql/03-nacos-config.sql`、`SuperAdminProperties.java`、`PasswordEncoderConfig.java`、`HotWeightProperties.java`、`EsIndexInitializer.java` ×2、`XxlJobProperties.java`
- **受影响文件（基础设施）**：`script/docker/docker-compose.yml`、`script/docker/.env`
- **受影响文件（前端）**：`vue-web-ui/vite.config.ts`、`vue-web-ui/packages/api/src/request.ts`、`vue-web-ui/packages/api/src/env.d.ts`、`vue-web-ui/.env.example`（新增）
- **行为影响**：无。仅注释/模板文本变更
- **验证方式**：后端 `mvn checkstyle:check`（注释不引入违规）、前端 `pnpm typecheck`、`docker compose config` 可解析、`git diff --stat` 仅注释变更

## Status

本 change 处于**验收收尾**阶段：上述 4 个子任务覆盖的文件注释均已提交至仓库（commit `71becfb`「为后端配置补充行尾注释与分组说明」等），本变更作为验收记录，含验收清单与验证命令（见 tasks.md）。