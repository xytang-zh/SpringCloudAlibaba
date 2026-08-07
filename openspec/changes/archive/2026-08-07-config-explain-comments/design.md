## Context

见 `proposal.md`。当前配置注释只写了「用途」，未讲清「生效链路」。已有基线：网关 `application.yml` 已用 `# =====` 分组与行尾注释（占位符如 `${NACOS_USERNAME:nacos}` 仅有「账号」级说明），`enrich-project-comments` 变更正在给配置加浅层注释。本变更在其之上做**原理深化**，不重复劳动。

关键事实（已核实）：
- `.gitignore` 仅忽略 `.env` / `.env.local` / `.env.*.local`，**`.env.example` 不受影响**，无需改 gitignore
- 配置消费端共 6 个 `@Value`/`@ConfigurationProperties` 类：`SuperAdminProperties`(auth)、`PasswordEncoderConfig`(common-web)、`XxlJobProperties`(common-xxljob)、`HotWeightProperties`(article)、`EsIndexInitializer`(article/comment ×2)
- 前端仅 `packages/api/src/request.ts` 使用 `import.meta.env.VITE_API_BASE_URL`，无 `.env*` 文件
- Nacos 配置单一数据源为 `script/sql/mysql/03-nacos-config.sql`（11 个 dataId）

## Goals / Non-Goals

**Goals:**
- 建立一套统一的「配置注释规范」，让新人能从配置文件定位到代码消费点、从代码反查配置文件来源
- 产出可并行执行的 todolist 任务文档（文件互不重叠）
- 产出并入根 `CLAUDE.md` 的「配置注释规范」章节草稿
- 新增 `.env.example` 模板（不参与构建）

**Non-Goals:**
- 不改变任何配置值、代码行为、接口契约
- 不修改 Nacos 实际配置，只注释 SQL 快照
- 不深入框架源码（只注释到「被哪个框架/类消费」这一层）

## Decisions

### D1. 配置文件注释格式（统一模板）

所有配置文件的注释采用「三段式」行尾注释，格式统一：

```
# {key}：{一句话用途}｜生效：{消费方全限定类名或框架装配点}｜链路：{如何被读取/何时生效}
```

- 消费方**必须**写全限定类名（如 `com.xytang.common.xxljob.config.XxlJobProperties`），便于 `Ctrl+点击` 跳转
- 框架装配点写框架术语（如 `Spring Boot 自动装配`、`Nacos 配置中心客户端`、`Dubbo Registry`）
- 分组注释用 `# ==== 组名 ====`（与网关现状一致，统一风格）

**替代方案**：仅行尾一句话注释。→ 否决：无法表达「生效链路」，新人仍不知配置被谁读取。

### D2. `${}` 占位符注释格式

每种占位符来源固定格式：

| 来源类型 | 示例 | 注释模板 |
|---------|------|---------|
| 系统环境变量 | `${NACOS_ADDR:127.0.0.1:8848}` | `← 环境变量 NACOS_ADDR（未设置默认 127.0.0.1:8848），由操作系统注入，被 Nacos 客户端读取` |
| Spring 内部属性 | `${spring.application.name}` | `← Spring 内置属性，来自 spring.application.name 配置，用于拼接 Nacos dataId` |
| 组合表达式 | `${spring.application.name}-${spring.profiles.active}.yaml` | 注释整条 dataId 拼接规则 |

**关键原则**：`${VAR:default}` 中，`VAR` 是**外部注入点**（环境变量/命令行参数/Jenkins），`:default` 是**兜底值**。注释必须同时说明两者，并指出消费组件。

### D3. 配置消费端 Java 代码注释格式

在类/字段 Javadoc 顶部统一加一行「配置来源」说明：

```
读取配置：{配置文件路径} 中 {完整 key}（默认值 ${xxx}），由 Spring 自动装配注入
```

- `@ConfigurationProperties` 类：注明 prefix 与对应 dataId
- `@Value` 字段：注明 key 与来源文件
- `EsIndexInitializer` 等读取索引配置的类：额外注明索引名来自哪个 dataId

### D4. `.env.example` 设计

- 位置：`vue-web-ui/.env.example`
- 内容：`VITE_API_BASE_URL=`（当前唯一被 `request.ts` 消费的变量）+ 注释模板：「每个变量的含义、默认值、被哪个文件消费」
- 注释风格对齐 `script/docker/.env`（该文件已用 `# 作用` 行头注释）
- 不参与构建：Vite 只加载 `.env`/`.env.local`/`.env.[mode]`，`.env.example` 天然被忽略，无需改配置
- 必须同步更新 `packages/api/src/env.d.ts` 的类型声明，保证两者一致

### D5. todolist 任务拆分（完全独立）

按「文件不重叠」原则拆分为 5 个任务文档 + 1 个规范文档，写入 `todolist/`：

| 编号 | 任务文档 | 覆盖文件 | 消费端 |
|------|---------|---------|--------|
| 05 | `05-配置注释规范与CLAUDE.md并入.md` | 规范文档（被其他任务引用）、根 `CLAUDE.md` 新章节草稿 | - |
| 06 | `06-配置注释-网关认证与父POM.md` | gateway/application.yml、auth/application.yml、父 pom.xml | `SuperAdminProperties`、`PasswordEncoderConfig` |
| 07 | `07-配置注释-业务服务与Nacos.md` | system/article/comment application.yml、`03-nacos-config.sql` | `HotWeightProperties`、`EsIndexInitializer`×2、`XxlJobProperties` |
| 08 | `08-配置注释-Docker基础设施.md` | docker-compose.yml、`.env` | - |
| 09 | `09-配置注释-前端与构建.md` | vite.config.ts、request.ts、env.d.ts、新增 `.env.example` | - |

- **唯一顺序约束**：05 先产出规范文档，其余 4 个任务引用它做样式对齐，但文件互不重叠，可并行
- 每个任务文档内附：文件清单、注释要点清单、验收命令
- 更新 `todolist/00-总览与任务索引.md` 登记 05-09

### D6. 规范文档并入 CLAUDE.md 的方式

`05-配置注释规范与CLAUDE.md并入.md` 内包含「待并入章节」全文，采用**草稿→审阅→并入**流程：
1. 05 产出草稿章节（含 D1-D4 的格式模板）
2. 用户审阅确认后，将章节并入根 `CLAUDE.md` 的代码规范区（§7.1 之后新增 §7.4「配置与占位符注释规范」）
3. 并入后 05 文档保留为「规范来源 + 任务清单」，标记已并入状态

## Risks / Trade-offs

- [注释与实现漂移] → 规范要求注释必须指向真实类名/组件，任务验收时 `grep` 校验消费端类存在
- [与 enrich-project-comments 冲突] → 两变更都改 application.yml；本变更聚焦「原理讲解」，若遇同一行注释冲突，以本变更深化版为准，并在任务文档标注
- [.env.example 与真实环境不符] → 模板只声明被代码实际消费的变量（`VITE_API_BASE_URL`），不臆造未使用变量
- [checkstyle 行宽] → 配置注释不受 Java checkstyle 约束；Java 消费端注释必须 ≤120 字符，任务验收含 `mvn checkstyle:check`

## Migration Plan

- 无部署/回滚：纯注释 + 新增模板文件，不触碰运行配置
- 验证：`mvn checkstyle:check`（后端）、`pnpm typecheck`（前端）、`git diff --stat`（确认仅注释新增）

## Open Questions

无（拆分维度、规范格式、前端范围均已与用户确认）。