# CLAUDE.md — spring-cloud-common-xxljob XXL-JOB 执行器装配

> 本文档面向 AI 编码助手，用于在 `spring-cloud-common-xxljob/` 目录下工作时提供模块约束与开发规范。
> 工作前**必须**先读取父目录 [`spring-cloud-common/CLAUDE.md`](../CLAUDE.md) 与 [`spring-cloud-alibaba/CLAUDE.md`](../../CLAUDE.md) 了解全局规范。

---

## 1. 模块定位

XXL-JOB 执行器自动装配层：业务服务声明依赖本模块并配置 `xxl.job.*` 后，启动即自动注册为 XXL-JOB 执行器，**无需业务方重复编写 `XxlJobSpringExecutor` 配置类**；同时提供 Job 侧日志工具 `JobLogUtil`。

| 维度 | 值 |
|------|-----|
| 顶级包 | `com.xytang.common.xxljob` |
| 父 POM | `com.xytang:spring-cloud-alibaba:1.0-SNAPSHOT` |
| 当前 artifactId | `spring-cloud-common-xxljob` |
| packaging | `jar` |
| 是否有代码 | ✅ 完整 |

---

## 2. 目录结构

```
spring-cloud-common-xxljob/
├── pom.xml
└── src/main/java/com/xytang/common/xxljob/
    ├── config/XxlJobAutoConfiguration.java   @AutoConfiguration：装配 XxlJobSpringExecutor
    ├── config/XxlJobProperties.java          @ConfigurationProperties(prefix="xxl.job")
    └── util/JobLogUtil.java                   Job 执行日志工具
```

---

## 3. 核心功能

| 类 | 职责 |
|----|------|
| `XxlJobAutoConfiguration` | `@ConditionalOnClass(XxlJobSpringExecutor)` + `xxl.job.enabled`（默认开启）装配执行器；`@EnableConfigurationProperties` 绑定 `XxlJobProperties` |
| `XxlJobProperties` | 前缀 `xxl.job` 的配置属性（enabled/admin.addresses/access-token/executor.appname/port/log-path/log-retention-days），由各服务 Nacos 服务级配置提供 |
| `JobLogUtil` | Job 内统一日志封装（`XxlJobLogger` 包装），任务日志可回溯到 XXL-JOB Admin |

---

## 4. 技术栈

| 技术 | 版本 | 用途 |
|------|------|------|
| XXL-JOB | 3.4.2 | 分布式任务调度（执行器侧） |

依赖来源：`xxl-job-core`，版本由父 POM `<properties>`（`<xxl-job.version>`）统一管理，本模块**不允许**自行声明版本。

---

## 5. 消费方与端口

| 消费方 | 执行器端口 |
|--------|-----------|
| `spring-cloud-auth` | 9999 |
| `spring-cloud-system` | 10000 |
| `spring-cloud-blog` | 10011 |

业务 Job 示例：`spring-cloud-blog` 的 `EsSyncCompensateJob`（ES 增量同步补偿）、`BrowseHistoryCleanJob`（浏览历史清理）、`spring-cloud-system` 的日志归档 Job。

---

## 6. 本模块规范与红线

- 构造器注入（`@RequiredArgsConstructor`），**禁止** `@Autowired` 字段注入
- `xxl.job.*` 配置由各服务 Nacos 配置提供，**禁止**硬编码；配置项注释遵循仓库「三段式」规范（key/消费方/链路）
- 执行器端口与 HTTP 端口在仓库端口分配总表中登记，新增执行器必须同步更新
- Job 内日志统一走 `JobLogUtil`，**禁止** `System.out.println`（checkstyle 红线）