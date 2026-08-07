## Why

学习项目的新人读者无法从 `application.yml` 与父 POM `<properties>` 追溯到配置的生效链路与消费方：`${}` 占位符（如 `${NACOS_ADDR:127.0.0.1:8848}`）解析到哪个值、由哪个组件消费，版本属性被哪个依赖/BOM 消费，均未讲清。本变更为网关、认证中心两份配置与父 POM 版本属性、两个消费端类补充**原理讲解型注释**，使读者能回答「这个配置在哪生效、被谁消费」与「这个 `${}` 解析到哪个值」。

## What Changes

纯注释/文档改动，**不改变任何运行行为、接口契约、依赖版本**。具体：

- **`spring-cloud-gateway/src/main/resources/application.yml`**：每个非自解释配置项补「生效 + 链路」三段式注释（Netty/WebFlux、Spring Boot ConfigData 加载器、Nacos 客户端消费、路由 filter 作用）；每个 `${VAR:default}` 占位符补「← 来源 + 兜底值 + 消费组件」
- **`spring-cloud-auth/src/main/resources/application.yml`**：同上（Tomcat 线程池、Servlet 容器、Nacos 消费、MVC 异步超时）
- **父 POM `spring-cloud-alibaba/pom.xml` `<properties>`**：30+ 版本属性由「仅用途」深化为「用途 + 被哪个依赖/BOM 消费」（如 `spring-boot.version → spring-boot-dependencies BOM import`）
- **`SuperAdminProperties.java`**（auth）：已有 Javadoc 注明 prefix，补充 `@ConfigurationProperties` 来源、key 完整路径、默认值、`@RefreshScope` 生效链路
- **`PasswordEncoderConfig.java`**（common-web）：已有 Javadoc，逐 `@Value` 字段补 `${key:default}` 来源注释

## Capabilities

### New Capabilities

（无 —— 纯注释/文档改动，不引入新运行能力）

### Modified Capabilities

（无 —— 不改变任何既有能力的 REQUIREMENTS，代码/行为不变，采用 `skip_specs: true`）

## Impact

- **affected modules（后端）**：`spring-cloud-alibaba/spring-cloud-gateway/src/main/resources/application.yml`、`spring-cloud-alibaba/spring-cloud-auth/src/main/resources/application.yml`、`spring-cloud-alibaba/pom.xml`（仅 properties 注释）、`spring-cloud-alibaba/spring-cloud-auth/src/main/java/com/xytang/auth/config/SuperAdminProperties.java`、`spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-web/src/main/java/com/xytang/common/web/config/PasswordEncoderConfig.java`
- **行为影响**：无，仅注释文本变更
- **验证方式**：`mvn checkstyle:check -pl spring-cloud-gateway,spring-cloud-auth` 通过（Java 注释不引入违规）；`git diff --stat` 确认仅注释新增

## Non-goals

- 不改变任何代码行为、接口契约、依赖版本（纯注释）
- 不修改 Nacos 上的实际配置内容
- 不新增业务功能、不重构代码结构
- 不写废话/翻译式注释
- 不覆盖 `config-explain-comments`（已归档总览变更）中 gateway/auth/pom 之外的 07-09 任务范围