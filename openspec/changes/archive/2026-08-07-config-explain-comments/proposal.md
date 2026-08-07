# Proposal: 配置文件与占位符「原理讲解」注释

## Why

用户是软件开发行业新人，基础语法已掌握，但对配置体系的底层原理不熟：配置文件里哪些配置项在哪生效、如何被消费、如何起作用；`${}` 占位符（如 `${spring.application.name}`、`${NACOS_USERNAME:nacos}`）究竟解析到哪个配置文件、默认值如何生效。当前项目部分配置注释只写了「用途」（如 `# 注册中心地址`），未讲清「生效链路」，新人无法从文件追溯到代码消费点。本变更按配置维度为全仓库配置与配置消费端补充**原理讲解型注释**，并以独立任务文档拆分，便于并行处理。

## What Changes

纯注释/文档改动 + 新增一个 `.env.example` 模板文件，**不改变任何运行行为、接口契约、依赖版本**。具体：

- **后端 5 个 `application.yml`**（gateway/auth/system/article/comment）：
  - 每个非自解释配置项补充「在哪生效、如何被消费」（指向消费端类/框架装配点）
  - 每个 `${VAR:default}` 占位符补充「解析来源」：系统环境变量（`NACOS_*`）→ 操作系统注入；`${spring.application.name}` → Spring 内部属性；Nacos dataId 拼接规则说明
- **Nacos 配置快照 `script/sql/mysql/03-nacos-config.sql`**：为 11 个 dataId（1 shared + 5 服务级 + 5 环境级）的关键配置项补充生效说明（哪个服务消费、作用于哪层）
- **配置消费端 Java 代码**（6 个类，`@Value`/`@ConfigurationProperties`）：`XxlJobProperties`、`HotWeightProperties`、`EsIndexInitializer`(×2)、`SuperAdminProperties`、`PasswordEncoderConfig` — 补充「读取配置文件来源 + key + 默认值来源」注释，形成 文件→代码 双向链路
- **Docker 基础设施**：`script/docker/docker-compose.yml` 各服务补「环境变量注入到哪个容器、被容器内哪个组件消费」；`script/docker/.env` 每个变量补「注入到 compose 的哪个 ${}、对应哪个服务」
- **前端**：`vite.config.ts`（proxy/插件/别名）、`packages/api/src/request.ts` 的 `import.meta.env.VITE_API_BASE_URL`、`env.d.ts` 补注释；**新增 `.env.example`** 模板（含每个变量的含义注释，符合 CLAUDE.md「URL 必须用环境变量」约定）
- **父 POM `spring-cloud-alibaba/pom.xml`**：`<properties>` 中 30+ 个版本属性补「用途 + 被哪个依赖消费」
- **交付物**：
  - 在 `todolist/` 下按配置维度拆分**多个完全独立的任务文档**（可并行处理），更新 `00-总览与任务索引.md`
  - 新增**单独的注释规范文档**（`todolist/` 下），作为拟并入根目录 `CLAUDE.md` 的「配置注释规范」章节草稿

## Capabilities

### New Capabilities

（无 —— 纯注释/文档改动，不引入新运行能力）

### Modified Capabilities

（无 —— 不改变任何既有能力的 REQUIREMENTS，代码/行为不变，采用 `skip_specs: true`）

## Impact

- **affected modules（后端）**：`spring-cloud-alibaba/spring-cloud-{gateway,auth}` `src/main/resources/application.yml`、`spring-cloud-alibaba/spring-cloud-services/spring-cloud-{system,article,comment}` `src/main/resources/application.yml`、`spring-cloud-alibaba/pom.xml`（仅注释）、`spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-{web,xxljob}/...`、`spring-cloud-alibaba/spring-cloud-auth/.../SuperAdminProperties.java`、`spring-cloud-alibaba/spring-cloud-services/spring-cloud-{article,comment}/.../EsIndexInitializer.java`
- **affected modules（基础设施）**：`script/docker/docker-compose.yml`、`script/docker/.env`、`script/sql/mysql/03-nacos-config.sql`
- **affected modules（前端）**：`vue-web-ui/vite.config.ts`、`vue-web-ui/packages/api/src/request.ts`、`vue-web-ui/packages/api/src/env.d.ts`、新增 `vue-web-ui/.env.example`
- **affected modules（文档/任务）**：`todolist/00-总览与任务索引.md`、新增 `todolist/05/06/07/08-配置注释-*.md`、新增 `todolist/配置注释规范.md`（待并入根 `CLAUDE.md`）
- **行为影响**：无。仅注释文本变更 + 新增 `.env.example`（不参与构建，Vite 不加载 `.example` 后缀）
- **验证方式**：后端注释不引入 checkstyle 违规（`mvn checkstyle:check`）；前端注释不影响 `pnpm typecheck`；`.env.example` 需加入 `.gitignore` 白名单确认（`.env*` 忽略规则下 `.env.example` 需显式放行，见设计文档）

## Non-goals

- 不改变任何代码行为、接口契约、依赖版本（纯注释）
- 不修改 Nacos 上的实际配置内容（只给 SQL 快照加注释）
- 不新增业务功能、不重构代码结构
- 不写废话/翻译式注释（`// 声明变量` 等）
- 不处理 `target/`、`node_modules/`、`dist/` 等构建产物目录
- 不修改 `enrich-project-comments` 已覆盖的通用注释（本变更只做**原理讲解**深化，冲突处以本变更为准协商）
- 不创建 `.env`（真实凭据文件，仅创建 `.env.example` 模板）