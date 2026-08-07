# 06-配置注释-网关认证与父POM

> 变更：`config-explain-comments`（openspec）
> 覆盖文件：`spring-cloud-gateway/src/main/resources/application.yml`、`spring-cloud-auth/src/main/resources/application.yml`、父 POM `spring-cloud-alibaba/pom.xml`、消费端 `SuperAdminProperties.java` / `PasswordEncoderConfig.java`
> 注释规范：**先读 `05-配置注释规范与CLAUDE.md并入.md` §7.4**（三段式注释 / `${}` 来源表 / 消费端 Javadoc）
> 与其他任务文件**无重叠**，可并行。

---

## 一、文件清单与注释要点

### 1. `spring-cloud-gateway/src/main/resources/application.yml`

| 配置项 | 注释要点 |
|--------|---------|
| `server.port: 8080` | 生效：Spring Boot 内嵌 Netty 服务器（WebFlux 响应式）；链路：启动时绑定 8080，接收全部 `/api` 请求 |
| `spring.application.name` | `${}` 来源：Spring 内置属性；作用：Nacos 服务注册名 + dataId 拼接前缀 |
| `spring.profiles.active: dev` | ${} 来源：可被 `SPRING_PROFILES_ACTIVE` 环境变量覆盖；作用：决定加载哪个环境级 dataId |
| `spring.main.allow-bean-definition-overriding` | 生效：Spring 容器；链路：网关与 SCA 适配 Bean 冲突兜底 |
| `spring.main.web-application-type: reactive` | 生效：Spring Boot 启动器；作用：强制 WebFlux 响应式，禁用 Servlet MVC |
| `spring.config.import` 三条 | 生效：Spring Boot `ConfigData` 加载器；链路：启动时从 Nacos 拉取 3 个 dataId，`optional:` 前缀=缺失不报错 |
| `${spring.application.name}.yaml` | dataId 拼接规则：`{服务名}.yaml` 服务级配置 |
| `${spring.application.name}-${spring.profiles.active}.yaml` | dataId 拼接规则：`{服务名}-{环境}.yaml` 环境级配置 |
| `spring.cloud.nacos.*` 全部 `${}` | 来源：环境变量 `NACOS_USERNAME/NACOS_PASSWORD/NACOS_ADDR/NACOS_NAMESPACE/NACOS_GROUP`（默认值见配置）；消费：Nacos 客户端（discovery 注册 + config 拉取） |
| `spring.cloud.nacos.config.file-extension` | 生效：Nacos config 客户端；作用：dataId 扩展名 |
| `spring.cloud.nacos.config.refresh-enabled` | 生效：Nacos config 客户端 + `@RefreshScope`；作用：配置动态刷新 |
| `spring.cloud.gateway.routes` | 生效：Spring Cloud Gateway 路由；链路：`lb://` 走 Nacos 服务发现负载均衡；`StripPrefix=2` 剥离 `/api/{服务}`；各 filter 作用 |

### 2. `spring-cloud-auth/src/main/resources/application.yml`

| 配置项 | 注释要点 |
|--------|---------|
| `server.port: 8081` | 生效：内嵌 Tomcat（Servlet MVC）；链路：网关 `lb://spring-cloud-auth` 转发到 8081 |
| `server.servlet.context-path: /` | 生效：Servlet 容器；作用：网关 `StripPrefix=2` 后根路径直接匹配 |
| `server.tomcat.max-threads / accept-count` | 生效：Tomcat 线程池；作用：并发上限与排队策略 |
| `spring.config.import` 三条 | 同网关，dataId 拼接规则（auth 服务级/环境级） |
| `spring.cloud.nacos.*` | 同网关（Nacos 消费：discovery + config） |
| `spring.mvc.async.request-timeout: 30s` | 生效：Spring MVC 异步请求；作用：防慢接口积压线程 |

### 3. 父 POM `spring-cloud-alibaba/pom.xml` `<properties>`

30+ 个版本属性，现有注释只写「用途」，需深化为「用途 + 被哪个依赖/BOM 消费」。消费方映射：

| 属性 | 消费方 |
|------|--------|
| `spring-boot.version` | `spring-boot-dependencies` BOM import |
| `spring-cloud.version` | `spring-cloud-dependencies` BOM import |
| `spring-cloud-alibaba.version` | `spring-cloud-alibaba-dependencies` BOM import |
| `dubbo.version` | Dubbo 相关依赖（SCA BOM 不管理，自引） |
| `sa-token.version` | `sa-token-bom` BOM import |
| `mybatis-plus.version` | `mybatis-plus-bom` BOM import |
| `dynamic-datasource.version` | `dynamic-datasource-spring-boot3-starter` |
| `shardingsphere.version` | `shardingsphere-jdbc` |
| `redisson.version` | `redisson-spring-boot-starter` |
| `caffeine.version` | `caffeine`（本地缓存） |
| `xxl-job.version` | `xxl-job-core`（执行器） |
| `hutool.version` | `hutool-bom` BOM import |
| `jsoup.version` | `jsoup`（XSS 过滤） |
| `bouncycastle.version` | `bcprov-jdk18on`（Argon2id） |
| `springdoc.version` | `springdoc-openapi-starter-webmvc-ui` |
| `knife4j.version` | `knife4j-openapi3-jakarta-spring-boot-starter` |
| `testcontainers.version` | `testcontainers-bom` BOM import |
| `testcontainers-redis.version` | `testcontainers-redis` |
| `archunit.version` | `archunit-junit5` |
| `wiremock.version` | `wiremock-standalone` |
| `maven-compiler-plugin.version` | `maven-compiler-plugin` |
| `maven-checkstyle-plugin.version` | `maven-checkstyle-plugin` |
| `versions-maven-plugin.version` | `versions-maven-plugin` |

### 4. 消费端类

| 类 | 注释要点 |
|----|---------|
| `SuperAdminProperties.java` | 已有 Javadoc 注明读取 `security.super-admin.*`（Nacos `spring-cloud-auth.yaml`）；补 `@Value`/prefix 来源说明 + key 完整路径 + 默认值 + 生效链路（`@RefreshScope` 动态刷新） |
| `PasswordEncoderConfig.java` | 已有 Javadoc 注明读取 `security.password.argon2.*`（Nacos `spring-cloud-shared.yaml`）；逐字段补 `${key:default}` 来源注释 |

---

## 二、验收

```bash
# 后端 checkstyle（注释不引入违规）
mvn checkstyle:check -pl spring-cloud-gateway,spring-cloud-auth

# 确认仅注释变更
git diff --stat
```

## 三、完成标准

- [ ] gateway/application.yml 全部 `${}` 与关键配置项已补「生效链路」注释
- [ ] auth/application.yml 同上
- [ ] 父 POM 每个 properties 属性已标注「消费方」
- [ ] 两个消费端类已补配置来源注释
- [ ] `mvn checkstyle:check` 通过