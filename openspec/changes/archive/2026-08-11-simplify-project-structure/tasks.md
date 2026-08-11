## 1. Baseline 提交（执行前置）

- [x] 1.1 落地当前工作区 baseline 提交：Conventional Commits、不新建分支、不提交半成品；提交前向用户展示 git status/diff 摘要并确认提交范围与 message
- [x] 1.2 确认提交成功后（`git log` 校验），再开始后续删除/改写操作，保证可回滚
- [x] 1.3 记录 baseline 提交的 message 与涉及文件清单，作为删除操作的回滚锚点

## 2. 根目录杂项清理

- [x] 2.1 删除未跟踪开发产物：`home-01.png`、`home-navbar.png`、`home.png`、`write-page.png`、`write-preview.png`、`login_tmp.sh`
- [x] 2.2 删除未跟踪分析笔记：`sca-system-db-table-analysis.md`
- [x] 2.3 `git rm` 误提交的 `.playwright-mcp/page-2026-08-06T20-34-01-148Z.yml`、`page-2026-08-06T20-34-29-554Z.yml`、`page-2026-08-06T20-36-10-765Z.yml`（目录保留，gitignore 已覆盖后续写入）
- [x] 2.4 删除已跟踪历史文档：`个人博客项目需求文档.md`（内容已被 openspec 各能力域规格取代）
- [x] 2.5 删除 `技术栈调整.md` 前，核对"推荐方案 A"决策结论已落位到对应 openspec specs（comment-postgres/mongodb-collections/infra-orchestration），并更新根 CLAUDE.md §10 设计与文档索引移除对它的引用

## 3. OpenSpec 变更清理

- [x] 3.1 用 `openspec archive` 归档 5 个已完成变更：`complete-missing-interfaces`、`enrich-project-comments`、`frontend-ui-redesign`、`md-editor-write-remove-summary`、`menu-enum-and-home-route`
- [x] 3.2 删除废弃空变更 `improve-comment-system`（0 任务，无 delta）
- [x] 3.3 检查上述已归档变更是否存在未落主的 delta 规格，如有则同步到 `openspec/specs/` 主规格（menu-enum-and-home-route 因规格漂移用 --skip-specs 归档，menu-model 新能力已手动同步到主规格）
- [x] 3.4 确认进行中变更（`enum-typed-status-fields`、`config-explain-gateway-auth-pom`）未被误动

## 4. README 重写

- [x] 4.1 按热门项目风格重写根 `README.md`：徽章带 / 一句话简介 / 功能特性 / 架构概览 / 技术栈表 / 快速开始（前端·后端·基础设施）/ 目录结构 / 文档导航
- [x] 4.2 校验 README 技术栈与根 CLAUDE.md §3 基线一致，不存在 `docs/` 死链与已移除技术栈（Spring AI/Warm-Flow/Seata/RabbitMQ/JimuReport）

## 5. CLAUDE.md 文档体系修正

- [x] 5.1 修正根 CLAUDE.md 过时口径：§6.1 业务服务"3 个（system/article/comment）"→"2 个（system/blog）"、公共子模块"7"→"8"（含 mongo/xxljob）；§10 移除对已删除文档的引用
- [x] 5.2 新增 `spring-cloud-common-mongo/CLAUDE.md`（定位/功能/技术栈/规范四要素）
- [x] 5.3 新增 `spring-cloud-common-xxljob/CLAUDE.md`（定位/功能/技术栈/规范四要素）
- [x] 5.4 核对 `spring-cloud-common/CLAUDE.md` 子模块索引补充 mongo/xxljob 条目与链接
- [x] 5.5 核对 `vue-web-ui/CLAUDE.md` 及前端各包 CLAUDE.md 与现状一致（无过时目录/端口引用）

## 6. 规格同步与收尾验证

- [x] 6.1 将本变更的 `module-docs`/`project-structure` delta 同步到主规格（`openspec sync` 或手动合并）
- [x] 6.2 `openspec validate` 全仓校验通过（无零 delta、无死链索引）
- [x] 6.3 抽查根 CLAUDE.md、README.md、spring-cloud-common/CLAUDE.md 三处口径一致（2 服务 + 8 common）
- [x] 6.4 向用户展示变更摘要（删除清单/新增文档/提交记录），确认后归档本变更