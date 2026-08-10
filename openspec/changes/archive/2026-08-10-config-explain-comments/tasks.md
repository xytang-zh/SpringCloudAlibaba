## 1. 子任务 06：网关认证与父 POM 注释

> 模块路径：`spring-cloud-gateway/src/main/resources/application.yml`、`spring-cloud-auth/src/main/resources/application.yml`、`spring-cloud-alibaba/pom.xml`、`SuperAdminProperties.java`、`PasswordEncoderConfig.java`
> 规范：`todolist/05` §7.4.1 / 7.4.2 / 7.4.3

- [x] 1.1 gateway/application.yml 全部 `${}` 与关键配置项已补「生效链路」注释
- [x] 1.2 auth/application.yml 同上
- [x] 1.3 父 POM 每个 `<properties>` 版本属性已标注「消费方（BOM/依赖）」
- [x] 1.4 SuperAdminProperties / PasswordEncoderConfig 已补配置来源 Javadoc

## 2. 子任务 07：业务服务与 Nacos 注释

> 模块路径：`spring-cloud-{system,article,comment}/src/main/resources/application.yml`、`script/sql/mysql/03-nacos-config.sql`、`HotWeightProperties.java`、`EsIndexInitializer.java`(article+comment)、`XxlJobProperties.java`
> 规范：`todolist/05` §7.4.1 / 7.4.2 / 7.4.3

- [x] 2.1 三个业务服务 application.yml 全部 `${}` 与关键配置项已补「生效链路」注释（`config.encode: UTF-8` 仅 system）
- [x] 2.2 03-nacos-config.sql 的 11 个 dataId 注释已标注「消费方 + 作用层」
- [x] 2.3 4 个消费端类已补配置来源注释

## 3. 子任务 08：Docker 基础设施注释

> 模块路径：`script/docker/docker-compose.yml`、`script/docker/.env`
> 规范：`todolist/05` §7.4.4

- [x] 3.1 `mysql` 服务：为 `NACOS_DB_PASSWORD` 标注「注入到 mysql 容器，被 `01-nacos-db.sh` 读取创建 nacos 账号」；为 `MYSQL_ROOT_PASSWORD`/`MYSQL_DATABASE` 标注「被 MySQL 官方镜像 entrypoint 消费」
- [x] 3.2 `nacos` 服务：为 `NACOS_AUTH_*`/`SPRING_DATASOURCE_*`/`MYSQL_SERVICE_*` 标注「注入到 nacos 容器，被镜像 JWT 认证 / 持久化 MySQL 消费」
- [x] 3.3 `postgres`/`elasticsearch`/`mongodb` 服务：为 `POSTGRES_PASSWORD`/`ELASTIC_PASSWORD`/`MONGO_INITDB_ROOT_*` 标注「被官方镜像 entrypoint 消费」
- [x] 3.4 `xxl-job` 服务：为 `PARAMS` 标注「被 xxl-job Admin 镜像作为 Spring 启动参数消费」
- [x] 3.5 `.env`：各变量已补「注入到 compose 的哪个 `${}` + 对应服务/消费方」，并标注后端读取同值的变量
- [x] 3.6 `docker compose config` 可解析

## 4. 子任务 09：前端与构建注释

> 模块路径：`vue-web-ui/vite.config.ts`、`vue-web-ui/packages/api/src/request.ts`、`vue-web-ui/packages/api/src/env.d.ts`、`vue-web-ui/.env.example`（新增）
> 规范：`todolist/05` §7.4.4 / 7.4.5

- [x] 4.1 vite.config.ts 已补 proxy/alias/插件「生效链路」注释
- [x] 4.2 request.ts 的 `VITE_API_BASE_URL` 已注明 env 来源与默认值行为
- [x] 4.3 env.d.ts 与 .env.example 注释一致
- [x] 4.4 `.env.example` 已创建且可被 git 跟踪

## 5. 验收（本变更收尾）

- [x] 5.1 后端 checkstyle 通过（注释不引入违规）：`mvn checkstyle:check -pl spring-cloud-services/spring-cloud-system,spring-cloud-services/spring-cloud-article,spring-cloud-services/spring-cloud-comment,spring-cloud-common/spring-cloud-common-xxljob`（0 violations，BUILD SUCCESS）
- [x] 5.2 前端 `pnpm typecheck` 通过（exit 0）+ `docker compose config` 可解析
- [x] 5.3 任务 07 相关文件 diff 已核对为纯注释/模板变更（application.yml 注释增益、HotWeightProperties Javadoc 增益、SQL/消费端类为新增注释文件）