## Why

根目录 README.md 严重过时：仍引用已删除的 `docs/` 目录与早已移除的 Spring AI / Warm-Flow / Seata / RabbitMQ / JimuReport 等技术栈，与实际结构完全脱节。同时根目录堆叠了 5 张开发截图、1 个临时脚本、2 份已被 openspec 规格取代的历史文档，openspec/changes 还冗余了 5 个已完成变更与 1 个废弃空变更。杂乱的结构与过时文档不利于学习，也让 Claude Code 每次定位都产生噪音，需要一次收敛与对齐。

## What Changes

- 删除根目录开发过程产物：`home-01.png`、`home-navbar.png`、`home.png`、`write-page.png`、`write-preview.png`、`login_tmp.sh`、`sca-system-db-table-analysis.md`
- 删除已被 openspec specs 取代的历史文档：`个人博客项目需求文档.md`、`技术栈调整.md`（决策结论并入对应 openspec spec，并更新根 CLAUDE.md §10 引用）
- 移除 3 个已被误提交的 `.playwright-mcp/page-*.yml`（`git rm`，`.gitignore` 已覆盖该目录）
- 归档 5 个已完成 OpenSpec 变更（`complete-missing-interfaces`、`enrich-project-comments`、`frontend-ui-redesign`、`md-editor-write-remove-summary`、`menu-enum-and-home-route`），删除 1 个废弃空变更（`improve-comment-system`，0 任务）
- 重写根 README.md：参考 GitHub 热门项目风格（徽章、项目简介、功能特性、架构概览、技术栈表、快速开始、目录结构、文档导航），对齐当前真实技术栈与结构
- 修正根 CLAUDE.md 过时信息（§6.1"3 个业务服务"→"2 个"、公共子模块"7"→"8"，§10 移除对已删文档的引用），新增 `spring-cloud-common-mongo/CLAUDE.md`、`spring-cloud-common-xxljob/CLAUDE.md`
- 同步修正 `module-docs` / `project-structure` 规格中过时的模块数量与目录引用
- **执行前先 git 提交当前工作区改动**（Conventional Commits，不新建分支，仅提交 baseline）

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `module-docs`: 覆盖范围随实际结构修正——公共层子模块 6→8（含 mongo/xxljob）、业务服务 3→2（system/blog）、移除已不存在的 docs/ 目录引用；新增"根 README.md 与当前结构/技术栈一致"要求
- `project-structure`: 修正公共层子模块数量 6→8（mongo/xxljob 已并入），保留模块清单同步补入这两个模块

## Impact

- **后端**：无业务代码改动。受影响文档：`spring-cloud-common/CLAUDE.md`（子模块索引修正）、新增 `spring-cloud-common-mongo/CLAUDE.md`、`spring-cloud-common-xxljob/CLAUDE.md`
- **前端**：无代码改动。`vue-web-ui/CLAUDE.md` 待核对索引是否与现状一致
- **根目录**：重写 `README.md`、修正 `CLAUDE.md`；删除 8 个杂项文件 + 3 个误提交的 `.playwright-mcp/*.yml`
- **openspec**：归档 5 变更、删除 1 废弃变更、修正 2 个规格（module-docs / project-structure）、新增本变更
- **文档一致性**：根 CLAUDE.md、module-docs、project-structure 三处口径对齐到实际结构（2 服务 + 8 common）

## Non-goals

- 不物理删除 `script/data/` 数据库数据卷与 `target/`、`logs/`、`dist/` 构建产物（已 gitignore，保持本地运行环境可用）
- 不改动任何后端/前端业务代码与模块划分（本文档仅做杂项清理与文档对齐）
- 不处理进行中的 OpenSpec 变更（`enum-typed-status-fields`、`config-explain-gateway-auth-pom`），保留原状
- 不重写各子模块 CLAUDE.md 全文，仅修正过时信息与补齐缺失文件