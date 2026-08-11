## ADDED Requirements

### Requirement: 根 README 与当前结构一致

仓库根 `README.md` SHALL 与当前真实技术栈与模块结构保持一致：不得引用已删除的目录（如 `docs/`）或已移除的技术栈（如 Spring AI、Warm-Flow、Seata、RabbitMQ、JimuReport），技术栈清单 SHALL 与根 `CLAUDE.md` 技术栈基线一致，目录结构 SHALL 与仓库实际结构一致。README 的更新 SHALL 作为结构或技术栈变更的一部分同步执行。

#### Scenario: README 无死链与过时引用

- **WHEN** 检查根 `README.md` 中引用的目录、文档与技术栈
- **THEN** 不存在指向已删除目录（`docs/`）或已移除文档的链接；技术栈与模块数量与根 `CLAUDE.md` §3 基线一致

#### Scenario: 技术栈变更同步 README

- **WHEN** 根 `CLAUDE.md` 技术栈基线或模块结构发生变更
- **THEN** 根 `README.md` 同步更新，不出现与 `CLAUDE.md` 不一致的描述

## MODIFIED Requirements

### Requirement: 文档覆盖范围

仓库 SHALL 在每个模块/服务目录下提供 CLAUDE.md，至少覆盖：仓库根、后端聚合（spring-cloud-alibaba）、公共层（spring-cloud-common）及其 8 个子模块（core/web/mybatis/redis/satoken/dubbo/mongo/xxljob）、网关、认证中心、services 聚合及其 2 个业务服务（system/blog）、前端 monorepo 根、单一根级应用、共享包（packages/*）、docker/。

#### Scenario: 覆盖率检查

- **WHEN** 遍历仓库所有模块/服务/应用/包目录（排除 node_modules、target、.git 等生成目录）
- **THEN** 每个目录下存在 CLAUDE.md，无缺失；已删除模块（7 个空壳服务、9 个 common 子模块、starters 聚合）的目录与文档不存在；`docs/` 目录已删除且不被任何 CLAUDE.md 引用

#### Scenario: 删除模块文档同步移除

- **WHEN** 删除 `spring-cloud-monitor` 等模块
- **THEN** 对应模块目录及其 CLAUDE.md 一并移除，父层文档索引不再引用