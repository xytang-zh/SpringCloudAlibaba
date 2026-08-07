## Context

见 `proposal.md`。本项目是学习向仓库，读者需能从配置文件追溯「生效链路」与「`${}` 解析来源」。注释规范定义在 `todolist/05-配置注释规范与CLAUDE.md并入.md` §7.4（三段式行尾注释 / `${}` 来源表 / 消费端 Javadoc），本 change 只覆盖 06 任务范围（网关 + 认证中心 + 父 POM + 两个消费端类），与 07-09 文件无重叠。

已核实事实：5 个目标文件当前已带注释（与已归档总览 change `config-explain-comments` 的 tasks `[x]` 一致），工作区有未提交修改。本 change 的 apply 阶段需**按规范逐文件核对**，缺漏处补齐，然后提交。

## Goals / Non-Goals

**Goals:**
- gateway/application.yml 全部 `${}` 与关键配置项补「生效链路」注释
- auth/application.yml 同上
- 父 POM 每个 `<properties>` 版本属性标注「消费方」
- 两个消费端类（SuperAdminProperties / PasswordEncoderConfig）补配置来源注释
- `mvn checkstyle:check -pl spring-cloud-gateway,spring-cloud-auth` 通过

**Non-Goals:**
- 不改变任何配置值、代码行为（纯注释）
- 不覆盖 07（业务服务/Nacos）、08（Docker）、09（前端）任务范围
- 不深入框架源码，只注释到「被哪个框架/类消费」这一层

## Decisions

### D1. 配置文件注释格式（三段式，对齐 05 规范 §7.4.1）

```
# {key}：{一句话用途}｜生效：{消费方全限定类名或框架装配点}｜链路：{如何被读取/何时生效}
```

- 消费方写全限定类名（如 `com.xytang.common.web.config.PasswordEncoderConfig`）或框架术语（`Nacos 配置中心客户端`、`Spring Boot ConfigData 加载器`）
- 分组注释用 `# ==== 组名 ====` 保持仓库统一风格

**替代方案**：仅行尾一句话。→ 否决：无法表达生效链路，新人仍不知配置被谁读取。

### D2. `${}` 占位符注释（对齐 §7.4.2）

```
${VAR:default} → ← {来源，如 环境变量 NACOS_ADDR}（未设置默认 {default}），被 {消费组件} 读取
```

- `VAR` 是外部注入点（环境变量/命令行），`:default` 是兜底值，两者都必须标注
- dataId 拼接用组合表达式（`${spring.application.name}-${spring.profiles.active}.yaml`）时注释整条拼接规则

### D3. 配置消费端 Java 注释（对齐 §7.4.3）

- `@ConfigurationProperties` 类：Javadoc 顶部注明 prefix、来源 dataId（如 Nacos `spring-cloud-auth.yaml`）、`@RefreshScope` 生效链路
- `@Value` 字段：行尾注明 `${key:default}` 的完整 key 与来源文件（如 `spring-cloud-shared.yaml`）

### D4. 验证

- Java 注释任一行 ≤120 字符（checkstyle `LineLength`）
- 注释中指向的消费端类名必须真实存在（`grep` 校验），禁止编造

## Risks / Trade-offs

- [注释与实现漂移] → 注释必须指向真实类名/组件，apply 时 `grep` 校验消费端类存在
- [与旧注释冲突] → 已存在浅层注释（`# 端口` 等）以深化版覆盖，不保留冗余
- [checkstyle 行宽] → 配置注释不受 Java checkstyle 约束；Java 消费端注释 ≤120 字符，验收含 `mvn checkstyle:check`