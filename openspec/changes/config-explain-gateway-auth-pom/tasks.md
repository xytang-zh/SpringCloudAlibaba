# Tasks: 配置注释-网关认证与父POM

> 实施说明：5 个目标文件已带注释（归档总览 change 已标记完成），本变更 apply 阶段**逐文件按 05 规范 §7.4 核对**，缺漏处补齐，再提交。验收命令注明所属模块路径。

## 1. 网关配置注释核对

- [x] 1.1 核对 `spring-cloud-alibaba/spring-cloud-gateway/src/main/resources/application.yml`：全部 `${}` 占位符已补「← 来源 + 兜底值 + 消费组件」注释（NACOS_USERNAME/PASSWORD/ADDR/NAMESPACE/GROUP、`${spring.application.name}`、dataId 拼接）
- [x] 1.2 核对关键配置项已补「生效 + 链路」三段式注释（server.port/Netty、profiles.active、allow-bean-definition-overriding、web-application-type、config.import、file-extension、refresh-enabled、routes 各 filter）
- [x] 1.3 缺漏处按 §7.4.1/7.4.2 补齐；消费端类名必须真实存在（grep 校验）

## 2. 认证中心配置注释核对

- [x] 2.1 核对 `spring-cloud-alibaba/spring-cloud-auth/src/main/resources/application.yml`：全部 `${}` 与关键配置项注释（server.port/Tomcat、servlet.context-path、max-threads/accept-count、config.import 三条、nacos.*、mvc.async.request-timeout）
- [x] 2.2 缺漏处按规范补齐

## 3. 父 POM 版本属性注释核对

- [x] 3.1 核对 `spring-cloud-alibaba/pom.xml` `<properties>`：每个版本属性已标注「消费方」（BOM import / 具体依赖 / Maven 插件），如 `spring-boot.version → spring-boot-dependencies BOM import`、`dynamic-datasource.version → dynamic-datasource-spring-boot3-starter`
- [x] 3.2 缺漏处补齐「用途 + 被谁消费」

## 4. 消费端类注释核对

- [x] 4.1 核对 `spring-cloud-alibaba/spring-cloud-auth/src/main/java/com/xytang/auth/config/SuperAdminProperties.java`：Javadoc 注明 prefix（security.super-admin）、来源 dataId（Nacos spring-cloud-auth.yaml）、key 完整路径、默认值、`@RefreshScope` 生效链路
- [x] 4.2 核对 `spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-web/src/main/java/com/xytang/common/web/config/PasswordEncoderConfig.java`：逐 `@Value` 字段补 `${key:default}` 来源注释，指向 Nacos spring-cloud-shared.yaml

## 5. 验收

- [x] 5.1 `mvn checkstyle:check -pl spring-cloud-gateway,spring-cloud-auth` 通过（Java 注释不引入违规）
- [x] 5.2 `git diff --stat` 确认本变更仅注释新增/深化，无行为变更（注：父 POM 另含范围外依赖管理变更，已单列说明）
- [ ] 5.3 提交：`docs(注释): 为网关与认证中心配置及父POM补充原理讲解注释`（**用户决定不提交，仅核对**；提交由用户手动执行，注意父 POM 混有 XXL-JOB/Mongo 依赖管理变更需拆分处理）