## Why

项目经"技术栈调整 + 后端整合简化"后，实际中间件布局（MongoDB/PostgreSQL 已落地、Elasticsearch/XXL-JOB 容器就绪待接入）与 4 份 CLAUDE.md 记录的技术栈基线严重漂移：根 CLAUDE.md 技术栈表缺 MongoDB/ES/XXL-JOB/PG，`spring-cloud-alibaba/CLAUDE.md` 仍把已落地的 ES/Mongo 列为"计划引入"，`spring-cloud-common/CLAUDE.md` 写 6 个子模块（实际 7 个，含 common-mongo）。CLAUDE.md 是 AI 助手唯一权威规范源，过时描述会直接导致下游产出错误的技术选型与结构假设。同时 OpenSpec 激活变更列表堆积已完成的 `fix-service-startup-errors`（proposal 中 SQL 路径过时），需归档收尾。

## What Changes

纯文档同步 + OpenSpec 收尾，不涉及任何代码行为变更：

1. **根 `CLAUDE.md`**：§3 技术栈表补 PostgreSQL 18 / MongoDB 8 / Elasticsearch 8.19.19（含 ik）/ XXL-JOB 3.4.2 四行；§5.3 基础设施端口表核对版本标注；§10 设计文档索引段（原指向已删除的 `docs/`）改为指向 `openspec/specs/` 与 `todolist/`。
2. **`spring-cloud-alibaba/CLAUDE.md`**：§3.2"计划引入"移除已落地的 MongoDB（归入已落地），ES 标注"容器已就绪、代码待 TASK-01 接入"；§2 结构树、§5 包命名、§15 common 子模块索引补 `common-mongo`；§17 映射表补 Mongo 归属 `spring-cloud-common-mongo`，ES/XXL-JOB 标注待 TASK-01/02 后补充。
3. **`spring-cloud-common/CLAUDE.md`**：子模块数量 6→7，补 `spring-cloud-common-mongo`（MongoTemplate 自动装配 + 三集合 + MongoLogWriter）；§6.2 自动装配状态更新（mongo 已声明 `AutoConfiguration.imports`）；§5 依赖映射补 auth/article 依赖 mongo。
4. **`spring-cloud-services/CLAUDE.md`**：存储布局明确"文章→MySQL `sca_system`、评论→PostgreSQL `sca_comment`、日志/埋点/草稿→MongoDB `sca_log`"；ES/XXL-JOB 标注待 TASK-01/02 落地后补充归属。
5. **根目录遗留 `TASK-01-flyway-enable.md` / `TASK-02-tech-stack-implementation.md`**：头部加"✅ 已完成（主体已落地）"状态标注，保留原位作历史依据，不删除。
6. **OpenSpec 收尾**：修正 `fix-service-startup-errors` proposal 中过时 SQL 路径（`docker/compose/init/sql/zz-nacos-config.sql` → `script/sql/mysql/03-nacos-config.sql`），确认 tasks 全勾后通过 `openspec archive` 归档；`improve-comment-system` 头部标注"暂缓，待技术栈任务完成后另开会话"。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

（无）

> 本变更为纯文档同步与工具收尾，无任何 spec 级行为变更，故 `.openspec.yaml` 声明 `skip_specs: true`（对齐 `enrich-project-comments` 先例）。

## Non-goals

- 不处理 TASK-01（ES 接入）/TASK-02（XXL-JOB 接入）的代码实现，仅将它们在文档中标注为"待接入"。
- 不对 `fix-login-frontend`（9/10）、`enrich-project-comments`（0/25）两个激活 change 做收尾，留待各自任务处理。
- 不删除根目录遗留 TASK-01/02.md（保留历史决策依据）。
- 不同步 `docs/requirements/` 等其他已删除文档（`docs/` 整体不再恢复）。

## Impact

- **affected 文档**：
  - `CLAUDE.md`（仓库根）
  - `spring-cloud-alibaba/CLAUDE.md`
  - `spring-cloud-alibaba/spring-cloud-common/CLAUDE.md`
  - `spring-cloud-alibaba/spring-cloud-services/CLAUDE.md`
  - `TASK-01-flyway-enable.md` / `TASK-02-tech-stack-implementation.md`（根目录，仅标注状态）
- **affected OpenSpec 变更**：
  - `openspec/changes/fix-service-startup-errors/`（proposal.md 路径修正 → 归档）
  - `openspec/changes/improve-comment-system/proposal.md`（头部标注暂缓）
- **代码/依赖**：无任何 Java/前端代码或依赖变更。