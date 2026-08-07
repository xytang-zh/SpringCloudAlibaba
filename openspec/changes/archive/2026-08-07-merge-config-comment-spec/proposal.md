# Proposal: 配置与占位符注释规范（§7.4）并入根 CLAUDE.md

## Why

`todolist/05-配置注释规范与CLAUDE.md并入.md` 已产出「配置与占位符注释规范」章节草稿（含 D1-D4 格式模板），并经用户审阅通过。但该规范目前只存在于任务文档中，尚未并入根 `CLAUDE.md` —— 06-09 配置注释任务均以该规范为格式基准，若不并入，后续 AI 在写配置注释时缺乏强制约束，规范无法真正落地为工程红线。

## What Changes

纯文档/规范变更，**不改变任何代码、配置值、运行行为、接口契约**：

- 在根 `CLAUDE.md` §7「全局代码规范」的 `7.3` 之后新增 `§7.4 配置与占位符注释规范`，内容为 05 文档「一」节草稿全文（含 7.4.1 三段式行尾注释、7.4.2 `${}` 占位符注释格式、7.4.3 配置消费端 Java 代码注释、7.4.4 `.env*` 与 Docker 变量注释、7.4.5 禁止项）
- 将 `todolist/05-配置注释规范与CLAUDE.md并入.md` 状态由「草稿待用户审阅」更新为「已并入」，补充已并入标记，文档保留为「规范来源 + 任务索引」
- 根 CLAUDE.md 无独立侧边索引区块，仅新增 §7.4 小节，不做其他索引更新

## Capabilities

### New Capabilities

（无 —— 纯文档变更，不引入新运行能力）

### Modified Capabilities

（无 —— 不改变任何既有能力的 REQUIREMENTS，采用 `skip_specs: true`）

## Impact

- **affected modules（文档）**：根 `CLAUDE.md`（§7 新增 7.4 小节）、`todolist/05-配置注释规范与CLAUDE.md并入.md`（状态更新为已并入）
- **行为影响**：无运行时行为变化。仅影响 AI 编码助手在仓库内写配置注释时的约束（新增强制规范）
- **验证方式**：`git diff --stat` 确认仅文档变更；`openspec validate` 校验 change 自身合法