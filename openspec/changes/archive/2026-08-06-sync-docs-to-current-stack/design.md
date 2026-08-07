## Context

现状（已逐一核实，见 proposal.md - What Changes）：

- 实际中间件布局：MongoDB（`spring-cloud-common-mongo` 已落地，声明了 `AutoConfiguration.imports`）、PostgreSQL（comment 已切 `sca_comment`）**已落地**；Elasticsearch / XXL-JOB **容器就绪、代码未接入**（父 POM 无 ES/XXL-JOB 依赖，`enable-xxl-job-scheduling` change 刚创建无任务）。
- 4 份 CLAUDE.md 均停留在"计划引入 / 6 个 common 子模块"的旧状态。
- OpenSpec 激活变更：`fix-service-startup-errors`（tasks 全勾 ✓ Complete，proposal 中 SQL 路径过时）、`improve-comment-system`（无 tasks，需标注暂缓）。

版本事实来源：以 `script/docker/docker-compose.yml` 镜像版本为准（PG 18 / mongo:8 / ES 8.19 含 ik / XXL-JOB 3.4.2），与父 POM 依赖、common 模块实体目录交叉核对。

## Goals / Non-Goals

**Goals:**
- 4 份 CLAUDE.md 技术栈表、模块结构、端口表与代码/compose 实际状态完全一致。
- 收尾 `fix-service-startup-errors`（改路径 + 归档）与 `improve-comment-system`（标注暂缓）。
- 根目录遗留 TASK-01/02.md 状态标明，消除"待办"误读。

**Non-Goals:**
- 不实现 ES/XXL-JOB 代码接入（TASK-01/02），仅在文档标注"待接入"。
- 不处理 `fix-login-frontend`、`enrich-project-comments` 两个激活 change。
- 不删除遗留 TASK-01/02.md 内容。

## Decisions

### D1：ES/XXL-JOB 文档标注采用"待接入"中间态

技术栈表新增 ES/XXL-JOB 行，用途/归属列注明"代码待 TASK-01/02 接入"；`spring-cloud-alibaba/CLAUDE.md` §3.2 计划引入表仅移除已落地的 MongoDB，ES 保留为"计划引入"但版本更新为 8.19.19 并标注"容器已就绪，代码待 TASK-01 接入"。

- **替代方案**：直接按 TASK-01/02 最终态写"已接入"。否决理由：代码未落地，文档超前会在验收时二次返工（todolist/00 明确"避免文档写了又改"）。
- **理由**：当前中间态真实反映"容器就绪、代码未接"，AI 助手不会被误导为 ES 已可调用，也不会漏掉已部署的中间件。

### D2：common 子模块数量以实体目录为准（7 个）

`spring-cloud-alibaba/spring-cloud-common/` 下实际含 core/dubbo/mongo/mybatis/redis/satoken/web 共 7 个子模块。所有文档的"6 个子模块"统一改为 7，并补 `common-mongo` 行（职责：MongoTemplate 自动装配 + 三集合 + `MongoLogWriter`；§6.2 自动装配状态改为"mongo 已声明 imports，其余按需补充"）。

### D3：根 CLAUDE.md §10 设计文档索引改指向而非删除

`docs/` 已从 git 删除，原 §10 索引段改为指向实际存在的 `openspec/specs/`（规范）与 `todolist/`（任务索引），保留"设计上下文"入口价值。

### D4：`fix-service-startup-errors` 先修路径再 `openspec archive`

归档前用 Edit 修正 `proposal.md` 与 `tasks.md` 中的旧 SQL 路径 `docker/compose/init/sql/zz-nacos-config.sql` → `script/sql/mysql/03-nacos-config.sql`（与 `spring-cloud-alibaba/CLAUDE.md` §11.4 一致），再执行 `openspec archive --change fix-service-startup-errors` 归档，避免将过时路径带入归档历史。

### D5：遗留 TASK-01/02.md 仅加状态标注，不移动

在文件头部状态行追加"✅ 已完成（主体已落地，留存作历史依据）"，保留原位（根目录），不 `git mv` 到 `todolist/archive/`——避免与 `todolist/` 新任务文档混放造成二次混乱，且保留历史决策依据。

## Risks / Trade-offs

- **[common-mongo 文档描述与代码漂移]** → 以实体目录 + `AutoConfiguration.imports` 实际内容为准描述，避免臆造类名。
- **[ES/XXL-JOB 版本后续变化]** → 文档标注版本来源为 compose（8.19/3.4.2），TASK-01/02 落地后再回填归属模块。
- **[归档后 `fix-service-startup-errors` 不可再激活]** → 归档前充分核对 tasks 全勾（已确认 ✓ Complete），且其为一次性基础设施修复，无再激活需求。
- **[§10 改指向后信息密度下降]** → 以 `openspec/specs/` + `todolist/` 替代原 docs 索引，二者均为当前真实维护中的文档源。