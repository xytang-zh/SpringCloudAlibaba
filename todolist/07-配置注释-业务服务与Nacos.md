# 07-配置注释-业务服务与Nacos

> 变更：`config-explain-comments`（openspec）
> 覆盖文件：`spring-cloud-{system,article,comment}/src/main/resources/application.yml`、`script/sql/mysql/03-nacos-config.sql`、消费端 `HotWeightProperties.java` / `EsIndexInitializer.java`(article+comment) / `XxlJobProperties.java`
> 注释规范：**先读 `05-配置注释规范与CLAUDE.md并入.md` §7.4**
> 与其他任务文件**无重叠**，可并行。

---

## 一、文件清单与注释要点

### 1. 三个业务服务 `application.yml`（system/article/comment）

结构与网关/认证一致，注释要点相同（端口/服务名不同）：

| 配置项 | 注释要点 |
|--------|---------|
| `server.port` | 生效：内嵌 Tomcat；链路：网关 `lb://{服务名}` 转发到本端口 |
| `spring.application.name` | Spring 内置属性：Nacos 注册名 + dataId 前缀 |
| `spring.config.import` 三条 | ConfigData 加载器；dataId 拼接规则（共享/服务级/环境级） |
| `spring.cloud.nacos.*` 全部 `${}` | 环境变量来源 + Nacos 客户端消费（discovery + config） |
| `spring.cloud.nacos.config.encode: UTF-8`（仅 system） | 生效：Nacos config 客户端；作用：配置内容解码字符集，默认 latin-1 会破坏中文 |
| `spring.cloud.nacos.config.refresh-enabled` | 动态刷新（配合 @RefreshScope） |

### 2. `script/sql/mysql/03-nacos-config.sql`（11 个 dataId）

每个 dataId 前的 `-- ` 注释需增强「哪个服务消费、作用于哪层」：

| dataId | 消费方 | 作用层 |
|--------|--------|--------|
| `spring-cloud-shared.yaml` | 全部 5 个服务 | 共享层：Redis 连接（Spring Data Redis）、Argon2id 密码参数（PasswordEncoderConfig） |
| `spring-cloud-gateway.yaml` | 网关 | 服务级：Sa-Token 网关侧基础项 |
| `spring-cloud-gateway-dev.yaml` | 网关（dev） | 环境级：dev 覆盖 |
| `spring-cloud-auth.yaml` | 认证中心 | 服务级：Sa-Token/风控/超管凭据（SuperAdminProperties） |
| `spring-cloud-auth-dev.yaml` | 认证中心（dev） | 环境级 |
| `spring-cloud-system.yaml` | 系统服务 | 服务级：数据源/MyBatis |
| `spring-cloud-system-dev.yaml` | 系统服务（dev） | 环境级 |
| `spring-cloud-article.yaml` | 文章服务 | 服务级：数据源/ES/热度权重（HotWeightProperties）/XXL-JOB |
| `spring-cloud-article-dev.yaml` | 文章服务（dev） | 环境级 |
| `spring-cloud-comment.yaml` | 评论服务 | 服务级：PG 数据源/ES |
| `spring-cloud-comment-dev.yaml` | 评论服务（dev） | 环境级 |

### 3. 消费端类

| 类 | 注释要点 |
|----|---------|
| `HotWeightProperties.java` | 补 `${blog.hot.*}` prefix 来源链路（Nacos spring-cloud-article.yaml）+ @RefreshScope 生效 |
| `EsIndexInitializer.java`(article+comment) | 补 `${app.es.full-sync-on-start:true}` 来源（Nacos 服务级配置）+ 各字段 key |
| `XxlJobProperties.java` | 类 Javadoc 补「读取 xxl.job.* 来源 dataId（服务级配置）+ 完整 key 树」 |

---

## 二、验收

```bash
# 后端 checkstyle（注释不引入违规）
mvn checkstyle:check -pl spring-cloud-services/spring-cloud-system,spring-cloud-services/spring-cloud-article,spring-cloud-services/spring-cloud-comment,-pl spring-cloud-common/spring-cloud-common-xxljob

# 确认仅注释变更
git diff --stat
```

## 三、完成标准

- [ ] 三个业务服务 application.yml 全部 `${}` 与关键配置项已补「生效链路」注释
- [ ] 03-nacos-config.sql 的 11 个 dataId 注释已标注消费方与作用层
- [ ] 4 个消费端类已补配置来源注释
- [ ] `mvn checkstyle:check` 通过