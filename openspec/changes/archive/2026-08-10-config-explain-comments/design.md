## Context

本变更覆盖 todolist 06-09 四个并行子任务，全部为配置/模板注释深化，目标读者是学习者。规范依据 `todolist/05` §7.4「配置与占位符注释规范」：三段式行尾注释、`${}` 来源表、消费端 Javadoc、`.env` 注释，要求读者能回答「配置在哪生效、被谁消费」与「`${}` 解析到哪个值」。

当前状态：四个子任务覆盖的文件注释均已提交至仓库（commit `71becfb`「为后端配置补充行尾注释与分组说明」等），本 change 处于**验收收尾**阶段，proposal.md 已给出动机与范围。

## Goals / Non-Goals

**Goals:**
- 建立配置/消费端注释的统一验收口径（对照 §7.4 三段式规范）
- 逐一核对 06-09 四个子任务覆盖的文件注释
- 跑后端 checkstyle 与前端 typecheck，验证注释不引入违规

**Non-Goals:**
- 不重新生成或二次改写已完成的注释（避免引入 diff 噪音）
- 不修改任何配置值/端口/依赖版本/镜像版本
- 不把 §7.4 规范并入根 CLAUDE.md（属于 todolist/05 范围）

## Decisions

- **验收方式：逐文件核对 + 构建验证，而非重新生成注释**。理由：文件注释已在仓库完成，本 change 只做验收记录。
- **注释规范一致性：以 §7.4 三段式格式为准**。`# {key}：{用途}｜生效：{消费方}｜链路：{读取路径}`；`${VAR:default}` 必须同时说明外部注入点（`VAR`）与兜底值（`:default`），并指出消费组件，禁止只写「默认值」。
- **消费方注释必须指向真实代码**：`@ConfigurationProperties` 类注明 prefix + 来源 dataId；`@Value` 字段注明 key + 来源文件；禁止编造类名/组件名（§7.4.5），验收时用 grep 佐证。
- **SQL dataId 注释格式**：`-- dataId={id}｜消费方：{服务}｜作用层：{共享/服务级/环境级}`，与 `03-nacos-config.sql` 现有 11 条注释对齐；content 与 md5 不因注释变更而改动。

## Risks / Trade-offs

- [注释指向的类名/文件路径过期] → 验收时 grep 核对 `XxlJobProperties`、`EsIndexInitializer`、`HotWeightProperties`、`SuperAdminProperties`、`PasswordEncoderConfig` 真实存在
- [SQL 快照 content 与 Nacos 实际配置漂移] → `03-nacos-config.sql` 是配置单一数据源，本次仅注释变更，不改 `content` 与 `md5`；若验收发现 content 与源码消费端不一致，另行开 change 处理
- [checkstyle 对注释行误报] → 行宽 ≤120、禁止 Tab、`RegexpSinglelineJava` 等规则对注释同样生效，用 `mvn checkstyle:check` 兜底验证