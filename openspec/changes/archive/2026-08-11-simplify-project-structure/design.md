## Context

动机与范围见 proposal.md。当前状态与约束：

- 根 README.md 引用已删除的 `docs/` 目录与已移除技术栈（Spring AI/Warm-Flow/Seata/RabbitMQ/JimuReport），技术栈表与真实结构严重脱节
- 根 CLAUDE.md 存在过时口径：§6.1"3 个业务服务（system/article/comment）"（实际为 system/blog 2 个）、"7 个公共子模块"（实际为 8 个含 mongo/xxljob）；§10 引用将被删除的 `技术栈调整.md`
- `module-docs`/`project-structure` 规格同样存在 6→8、3→2、引用 docs/ 的脱节
- 根目录有 5 张截图、1 个临时脚本、2 份被 openspec 取代的历史文档、3 个误提交的 `.playwright-mcp/*.yml`
- openspec/changes 有 5 个已完成变更 + 1 个废弃空变更
- 公共层 `common-mongo`、`common-xxljob` 已存在于 POM 但缺各自 CLAUDE.md

## Goals / Non-Goals

**Goals:**
- 根目录收敛到"仅保留必要文件"，消除学习噪音
- README/CLAUDE.md/openspec 规格三方口径对齐到实际结构
- 为 Claude Code 提供可快速定位的文档导航
- 执行前先落地 baseline 提交（Conventional Commits、不建分支）

**Non-Goals:**
- 不物理删除已 gitignore 的 target/logs/dist/script-data（保持本地运行环境可用）
- 不重构后端/前端模块划分与业务代码
- 不动进行中的变更（enum-typed-status-fields、config-explain-gateway-auth-pom）

## Decisions

### 1. README 重写风格：参考 GitHub 热门项目「分层信息架构」

采用「首屏即结论」结构：徽章带 → 一句话简介 → 功能特性点 → 架构概览 → 技术栈表 → 快速开始（前端/后端/基础设施三线）→ 目录结构 → 文档导航。对齐当前真实技术栈（Spring Cloud Alibaba 2025.0.0.0 / Sa-Token / MyBatis-Plus / PG18 / ES / MongoDB / Vue3+Naive UI）。替代方案：不重写只补丁——被否，当前 README 整体过时，补丁成本高于重写。

### 2. openspec 变更归档：用 `openspec archive` 而非手动移动

已完成变更用 `openspec archive` 命令归档（保持 OpenSpec 元数据一致），废弃空变更 `improve-comment-system` 直接删除目录。替代方案：手动 mv——被否，会破坏 `.openspec.yaml` 与归档索引。

### 3. 历史文档删除 + 决策结论落位

- `技术栈调整.md`：删除前把「推荐方案 A」的决策结论核对进 `openspec/specs/` 对应规格（comment-postgres/mongodb-collections/infra-orchestration 已承载），并更新根 CLAUDE.md §10 设计与文档索引，移除对它的引用
- `个人博客项目需求文档.md`：内容已被各能力域规格逐条覆盖，直接删除
- `Markdown编辑器与个人主页调研说明.md`、`sca-system-db-table-analysis.md`：无引用、无独立价值，删除

### 4. CLAUDE.md 修正策略：只改脱节行，不重写全文

根 CLAUDE.md 仅在 §6.1/§10 等处做最小修正；新增 `spring-cloud-common-mongo/CLAUDE.md`、`spring-cloud-common-xxljob/CLAUDE.md`，内容遵循 `module-docs` 规格四要素（定位/功能/技术栈/规范）。替代方案：逐模块全文重写——被否，其余模块 CLAUDE.md 已满足 `module-docs` 内容要求，重写是噪音。

### 5. 执行顺序：先提交 baseline，再删改

当前工作区有大量未提交改动（enum 字段枚举化等在途功能）。先按 Conventional Commits 提交一个 baseline（type 取 `refactor`/`chore`，scope 按涉及模块），确保删除操作可回滚、diff 干净。不新建分支。

## Risks / Trade-offs

- [删除 `技术栈调整.md` 后决策依据丢失] → 先核对决策结论已落入 openspec specs，再删除；CLAUDE.md §10 同步移除引用
- [归档/删除变更时误动进行中变更] → 只处理确认的 5+1 个；`enum-typed-status-fields`、`config-explain-gateway-auth-pom` 明确排除（进行中）
- [README 重写后与根 CLAUDE.md 口径二次漂移] → 以 CLAUDE.md §3 技术栈基线为唯一事实源，README 引用它而非另写一套
- [`.playwright-mcp/*.yml` 误删其他内容] → 仅 `git rm` 这 3 个已跟踪文件，目录本身保留（gitignore 已忽略后续写入）
- [baseline 提交误含在途未完成代码] → 提交前由用户确认提交范围与 message，避免把半成品混入

## Migration Plan

1. 用户确认后落地 baseline 提交（git add 指定文件 + Conventional message）
2. 删除根目录 8 个杂项文件 + `git rm` 3 个 `.playwright-mcp` yml
3. 归档 5 个已完成变更、删除 `improve-comment-system`
4. 重写 README.md、修正根 CLAUDE.md、新增 2 个 common 子模块 CLAUDE.md
5. 将本变更 delta 同步到主规格（module-docs/project-structure）
6. 回滚策略：全部为文档/删除操作，删除文件可从 git 历史恢复；无代码回滚面

## Open Questions

无（决策点已通过用户确认收敛）。