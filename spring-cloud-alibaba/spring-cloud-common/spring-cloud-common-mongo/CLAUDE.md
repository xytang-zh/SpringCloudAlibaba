# CLAUDE.md — spring-cloud-common-mongo MongoDB 公共能力

> 本文档面向 AI 编码助手，用于在 `spring-cloud-common-mongo/` 目录下工作时提供模块约束与开发规范。
> 工作前**必须**先读取父目录 [`spring-cloud-common/CLAUDE.md`](../CLAUDE.md) 与 [`spring-cloud-alibaba/CLAUDE.md`](../../CLAUDE.md) 了解全局规范。

---

## 1. 模块定位

MongoDB 公共能力自动装配层：补充 `MongoLogWriter` 写入封装与操作日志/文章草稿集合文档，供操作日志切面、文章草稿箱、行为埋点复用。**依赖 Spring Boot 的 `spring-boot-starter-data-mongodb` 自动配置**（MongoClient/MongoTemplate 由 Spring Boot 提供），本模块只补充业务封装，业务方加依赖 + 配置连接即用，无需手动 `@Import`。

| 维度 | 值 |
|------|-----|
| 顶级包 | `com.xytang.common.mongo` |
| 父 POM | `com.xytang:spring-cloud-alibaba:1.0-SNAPSHOT` |
| 当前 artifactId | `spring-cloud-common-mongo` |
| packaging | `jar` |
| 是否有代码 | ✅ 完整 |

---

## 2. 目录结构

```
spring-cloud-common-mongo/
├── pom.xml
└── src/main/java/com/xytang/common/mongo/
    ├── config/MongoAutoConfiguration.java   @AutoConfiguration：装配 MongoLogWriter
    ├── document/OperationLogDoc.java        操作日志集合文档（@Document）
    ├── document/ArticleDraftDoc.java        文章草稿集合文档（@Document）
    └── writer/MongoLogWriter.java           MongoTemplate 通用写入封装
```

---

## 3. 核心功能

| 类 | 职责 |
|----|------|
| `MongoAutoConfiguration` | `@ConditionalOnClass(MongoTemplate.class)` + `@ConditionalOnProperty(spring.data.mongodb.uri)` 条件装配 `MongoLogWriter`；`@ConditionalOnMissingBean` 允许业务方覆盖 |
| `MongoLogWriter` | 操作日志/文章草稿的通用写读封装，供 `common-web` 的 `OperationLogAspect` 与 blog 草稿箱复用；集合与索引由 `script/sql/mongodb/01-init-collections.js` 初始化 |
| `OperationLogDoc` | 操作日志文档映射（写入 `spring-cloud-common` 库） |
| `ArticleDraftDoc` | 文章草稿文档映射（写入 `spring-cloud-blog` 库） |

---

## 4. 技术栈

| 技术 | 版本 | 用途 |
|------|------|------|
| MongoDB | mongo:8 | 日志/草稿/埋点文档库 |
| Spring Data MongoDB | 随 Spring Boot 3.5 管理 | MongoTemplate 访问 |

依赖来源：`spring-boot-starter-data-mongodb`，版本由父 POM `<properties>` 统一管理，本模块**不允许**自行声明版本。

---

## 5. 消费方

| 消费方 | 用途 |
|--------|------|
| `spring-cloud-common-web` | `OperationLogAspect` 异步写操作日志 |
| `spring-cloud-blog` | 文章草稿箱、浏览历史 |
| `spring-cloud-auth` | 行为埋点（就近写入） |

---

## 6. 本模块规范与红线

- 构造器注入（`@RequiredArgsConstructor`），**禁止** `@Autowired` 字段注入
- 集合文档统一用 `@Document` 注解映射，业务方**禁止**直接操作 `MongoTemplate`，应走 `MongoLogWriter`
- 连接配置走各服务 Nacos 配置的 `spring.data.mongodb.uri`，禁止硬编码
- 无 MongoDB 依赖或未配置连接时，自动装配默认不生效（条件装配兜底）