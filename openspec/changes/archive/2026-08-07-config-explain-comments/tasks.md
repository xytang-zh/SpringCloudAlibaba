# Tasks: 配置文件与占位符「原理讲解」注释

> 实施说明：每个 Group 先创建对应的 `todolist/` 任务文档，再按文档中列出的文件清单与注释要点执行实际注释。任务文档即并行运行时的独立单元，文件互不重叠。

## 1. 注释规范与总览

- [x] 1.1 创建 `todolist/05-配置注释规范与CLAUDE.md并入.md`：写入拟并入根 CLAUDE.md 的「配置与占位符注释规范」章节草稿（含 D1 配置项三段式注释、D2 占位符来源注释、D3 消费端代码注释、D4 `.env.example` 模板的格式模板与示例）
- [x] 1.2 更新 `todolist/00-总览与任务索引.md`：登记新任务 05-09，标注 05 为顺序前置、06-09 可并行

## 2. 网关、认证中心与父 POM

- [x] 2.1 创建 `todolist/06-配置注释-网关认证与父POM.md`：列出文件清单（gateway/application.yml、auth/application.yml、父 `pom.xml`）与每处注释要点
- [x] 2.2 按规范为 `spring-cloud-gateway/src/main/resources/application.yml` 全部占位符与配置项补充「生效链路」注释（Nacos 客户端消费、Spring Boot 装配点、dataId 拼接规则）
- [x] 2.3 按规范为 `spring-cloud-auth/src/main/resources/application.yml` 补充同类注释
- [x] 2.4 为父 POM `spring-cloud-alibaba/pom.xml` 的 `<properties>` 30+ 版本属性补「用途 + 被哪个依赖消费」注释
- [x] 2.5 为消费端类补注释：`SuperAdminProperties.java`、`PasswordEncoderConfig.java`（注明读取的 key 与来源文件/默认值）
- [x] 2.6 验收：`mvn checkstyle:check -pl spring-cloud-gateway,spring-cloud-auth` 通过；`git diff --stat` 确认仅注释

## 3. 业务服务与 Nacos 配置

- [x] 3.1 创建 `todolist/07-配置注释-业务服务与Nacos.md`：列出文件清单（system/article/comment application.yml、`script/sql/mysql/03-nacos-config.sql`）与注释要点
- [x] 3.2 按规范为 `spring-cloud-services/spring-cloud-{system,article,comment}/src/main/resources/application.yml` 补充「生效链路」注释
- [x] 3.3 为 `script/sql/mysql/03-nacos-config.sql` 的 11 个 dataId 关键配置项补充「哪个服务消费、作用于哪层」注释
- [x] 3.4 为消费端类补注释：`HotWeightProperties.java`、`EsIndexInitializer.java`(article+comment)、`XxlJobProperties.java`（注明读取的 key 与来源 dataId/默认值）
- [x] 3.5 验收：`mvn checkstyle:check`（全量）通过

## 4. Docker 基础设施

- [x] 4.1 创建 `todolist/08-配置注释-Docker基础设施.md`：列出文件清单（`script/docker/docker-compose.yml`、`script/docker/.env`）与注释要点
- [x] 4.2 为 `docker-compose.yml` 各服务补注释：环境变量注入到哪个容器、被容器内哪个组件消费、端口映射用途
- [x] 4.3 为 `script/docker/.env` 每个变量补注释：注入到 compose 的哪个 `${}`、对应哪个服务（对已有行头注释做深化）
- [x] 4.4 验收：`docker compose -f script/docker/docker-compose.yml config` 可解析（注释不影响 YAML 语法）、`git diff --stat` 确认仅注释

## 5. 前端与构建

- [x] 5.1 创建 `todolist/09-配置注释-前端与构建.md`：列出文件清单（vite.config.ts、request.ts、env.d.ts、新增 .env.example）与注释要点
- [x] 5.2 为 `vue-web-ui/vite.config.ts` 补注释：proxy 目标、插件链作用、别名解析
- [x] 5.3 为 `vue-web-ui/packages/api/src/request.ts` 的 `import.meta.env.VITE_API_BASE_URL` 与 `env.d.ts` 补注释（注明 env 来源与默认值行为）
- [x] 5.4 新增 `vue-web-ui/.env.example`：含 `VITE_API_BASE_URL` 及含义注释，与 env.d.ts 类型保持一致
- [x] 5.5 验收：`pnpm typecheck` 通过；确认 `.env.example` 可被 git 跟踪（未被 `.env*` 规则忽略）

## 6. 收尾

- [x] 6.1 全量校验：`mvn checkstyle:check`（后端根目录）、`pnpm typecheck`（前端）均通过
- [x] 6.2 复查 05 规范文档与全部任务文档一致性，确认 05 中「待并入 CLAUDE.md」章节已标为待用户审阅状态