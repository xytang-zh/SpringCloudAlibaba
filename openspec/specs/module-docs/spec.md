## Purpose

定义 sca-fullstack-lab 的 CLAUDE.md 文档体系规范，要求仓库内每个模块、服务、应用、共享包及基础设施目录均有对应 CLAUDE.md，父模块文档记录子模块职责与索引，并保证全仓文档索引一致性，作为 AI 助手与开发者在本仓库工作的统一入口。
## Requirements
### Requirement: 文档覆盖范围

仓库 SHALL 在每个模块/服务目录下提供 CLAUDE.md，至少覆盖：仓库根、后端聚合（spring-cloud-alibaba）、公共层（spring-cloud-common）及其 8 个子模块（core/web/mybatis/redis/satoken/dubbo/mongo/xxljob）、网关、认证中心、services 聚合及其 2 个业务服务（system/blog）、前端 monorepo 根、单一根级应用、共享包（packages/*）、docker/。

#### Scenario: 覆盖率检查

- **WHEN** 遍历仓库所有模块/服务/应用/包目录（排除 node_modules、target、.git 等生成目录）
- **THEN** 每个目录下存在 CLAUDE.md，无缺失；已删除模块（7 个空壳服务、9 个 common 子模块、starters 聚合）的目录与文档不存在；`docs/` 目录已删除且不被任何 CLAUDE.md 引用

#### Scenario: 删除模块文档同步移除

- **WHEN** 删除 `spring-cloud-monitor` 等模块
- **THEN** 对应模块目录及其 CLAUDE.md 一并移除，父层文档索引不再引用

### Requirement: 文档内容要求

每个模块的 CLAUDE.md SHALL 至少包含：模块定位与作用、核心功能清单（主要实现的功能）、所用技术栈（框架/中间件及版本，与父 POM/package.json 已声明版本一致）、关键接口或任务（如适用）、本模块特有的开发规范与红线。父模块（聚合层）CLAUDE.md SHALL 额外包含：聚合定位、子模块清单（名称/端口/作用）、子模块 CLAUDE.md 索引，以及**"技术栈 → 模块"映射表**（每个技术栈唯一归属到承载它的模块，便于快速定位）。

#### Scenario: 内容完整性抽查

- **WHEN** 抽查任意模块的 CLAUDE.md
- **THEN** 存在模块定位、核心功能、技术栈、规范/红线四部分；聚合层文档还存在子模块清单与索引链接

#### Scenario: 技术栈版本一致性

- **WHEN** 比对模块 CLAUDE.md 中声明的框架版本与父 POM `<properties>` / package.json 声明
- **THEN** 两者一致，无凭空编造版本号

#### Scenario: 技术栈映射表存在且唯一

- **WHEN** 查看后端聚合层（`spring-cloud-alibaba/CLAUDE.md`）或公共层（`spring-cloud-common/CLAUDE.md`）的"技术栈 → 模块"映射表
- **THEN** 每个技术栈条目（如 Redis、Sa-Token、MyBatis-Plus、Dubbo、Redisson、dynamic-datasource）唯一指向一个保留模块，且映射对应关系与模块实际 POM 依赖一致

#### Scenario: 映射表不含已删除模块

- **WHEN** 检查"技术栈 → 模块"映射表
- **THEN** 不存在指向已删除模块（如 `spring-cloud-common-mq`、`spring-cloud-common-netty`）的条目

### Requirement: 父模块子模块索引

父模块 CLAUDE.md SHALL 列出其全部子模块，包含：名称、端口/用途摘要、作用说明与子模块 CLAUDE.md 的相对路径链接；子模块 CLAUDE.md SHALL 声明其父文档的读取顺序（根 → 聚合 → 本模块），形成可导航的文档树。

#### Scenario: 索引链接有效性

- **WHEN** 从仓库根 CLAUDE.md 沿聚合层文档逐级导航至任意叶子模块（如某个业务服务）
- **THEN** 每一级的 CLAUDE.md 索引均可通过相对路径定位到下一级文档，且被索引文件真实存在

#### Scenario: 职责继承

- **WHEN** 修改父模块 CLAUDE.md 中的子模块清单
- **THEN** 对应的子模块文档同步更新，不出现索引到不存在的模块或遗漏新增模块

### Requirement: 文档同步维护

对项目结构、端口、服务职责、依赖版本、跨端契约的任何变更，SHALL 同步更新受影响的全部 CLAUDE.md（仓库根、聚合层、子模块三层），禁止出现文档与代码事实不一致。

#### Scenario: 结构变更后一致性

- **WHEN** 服务数量、端口或模块清单发生变更（如本次新增 2 个服务）
- **THEN** 仓库根、spring-cloud-alibaba 聚合、spring-cloud-services 聚合及新增服务文档同步更新，重新满足覆盖率与索引有效性要求

### Requirement: 根 README 与当前结构一致

仓库根 `README.md` SHALL 与当前真实技术栈与模块结构保持一致：不得引用已删除的目录（如 `docs/`）或已移除的技术栈（如 Spring AI、Warm-Flow、Seata、RabbitMQ、JimuReport），技术栈清单 SHALL 与根 `CLAUDE.md` 技术栈基线一致，目录结构 SHALL 与仓库实际结构一致。README 的更新 SHALL 作为结构或技术栈变更的一部分同步执行。

#### Scenario: README 无死链与过时引用

- **WHEN** 检查根 `README.md` 中引用的目录、文档与技术栈
- **THEN** 不存在指向已删除目录（`docs/`）或已移除文档的链接；技术栈与模块数量与根 `CLAUDE.md` §3 基线一致

#### Scenario: 技术栈变更同步 README

- **WHEN** 根 `CLAUDE.md` 技术栈基线或模块结构发生变更
- **THEN** 根 `README.md` 同步更新，不出现与 `CLAUDE.md` 不一致的描述

