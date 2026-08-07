## 1. 根 CLAUDE.md 同步

- [x] 1.1 §3 技术栈表新增 4 行：PostgreSQL 18（评论库）、MongoDB mongo:8（日志/埋点/草稿箱）、Elasticsearch 8.19.19 含 ik（全文检索）、XXL-JOB 3.4.2（调度），版本与 `script/docker/docker-compose.yml` 对齐
- [x] 1.2 §5.3 基础设施端口表核对：MongoDB 版本标注（如含 7.0+ 改为 8）、ES 9200/9300 与 XXL-JOB 8099 确认无误
- [x] 1.3 §2 顶层结构 `spring-cloud-common` 括号注"6 个子模块"改为"7 个子模块"（或删数量表述）
- [x] 1.4 §6.1 后端聚合工程 common 子模块索引描述确认含 mongo
- [x] 1.5 §10 设计文档索引段（原指向已删除 `docs/`）改为指向 `openspec/specs/` 与 `todolist/`

## 2. spring-cloud-alibaba/CLAUDE.md 同步

- [x] 2.1 §3.2 计划引入表：移除已落地的 MongoDB 7.0+ 行；ElasticSearch 8.15+ 行版本更新为 8.19.19 并标注"容器已就绪，代码待 TASK-01 接入"
- [x] 2.2 §2 顶层模块结构 `spring-cloud-common` 下补 `spring-cloud-common-mongo`（日志/埋点/草稿箱）
- [x] 2.3 §5 包命名规范 `com.xytang.common` 下补 `mongo` 包
- [x] 2.4 §15.2 common 子模块索引（6 个）补 mongo 行，数量改 7
- [x] 2.5 §17 技术栈→模块映射表补 MongoDB → `spring-cloud-common-mongo`；ES/XXL-JOB 行标注"待 TASK-01/02 落地后补充归属"
- [x] 2.6 §1 定位"6 个公共模块"改为"7 个公共模块"

## 3. spring-cloud-common/CLAUDE.md 同步

- [x] 3.1 §1/§2 子模块数量 6→7，补 `spring-cloud-common-mongo`（职责：MongoTemplate 自动装配 + 三集合文档 + MongoLogWriter）
- [x] 3.2 §3 子模块清单表加一行 mongo（代码状态 ✅ 完整，含 `AutoConfiguration.imports`）
- [x] 3.3 §6.2 自动装配规范"当前均未声明 imports"改为"mongo 已启用 imports，其余子模块按需补充"
- [x] 3.4 §5 公共能力→业务模块依赖映射补 auth/article 依赖 mongo 的行

## 4. spring-cloud-services/CLAUDE.md 同步

- [x] 4.1 存储布局（§4.2/§4.3 技术栈或专门段落）明确：文章/分类/标签/计数 → MySQL `sca_system`；评论 → PostgreSQL `sca_comment`；操作日志/埋点/草稿 → MongoDB `sca_log`
- [x] 4.2 补 ES 检索 / XXL-JOB 任务的归属说明，标注"待 TASK-01/02 落地后补充"

## 5. 根目录遗留 TASK 文件状态标注

- [x] 5.1 `TASK-01-flyway-enable.md` 头部状态追加"✅ 已完成（主体已落地，留存作历史依据）"
- [x] 5.2 `TASK-02-tech-stack-implementation.md` 头部状态追加"✅ 已完成（主体已落地，留存作历史依据）"

## 6. OpenSpec 收尾

- [x] 6.1 `fix-service-startup-errors/proposal.md` 中 `docker/compose/init/sql/zz-nacos-config.sql` 路径改为 `script/sql/mysql/03-nacos-config.sql`
- [x] 6.2 `fix-service-startup-errors/tasks.md` 中 §2.1 旧 SQL 路径同步修正（保持可追溯）
- [x] 6.3 确认 `fix-service-startup-errors` tasks 全勾（`openspec list` 显示 ✓ Complete）后执行 `openspec archive --change fix-service-startup-errors`
- [x] 6.4 `improve-comment-system/proposal.md` 头部标注"暂缓，待技术栈任务（TASK-01/02/03）完成后另开会话"

## 7. 验收

- [x] 7.1 4 份 CLAUDE.md 技术栈版本与 compose/父 POM 完全一致，无"计划引入已落地的 ES/Mongo"描述
- [x] 7.2 `spring-cloud-common` 相关文档全部显示 7 个子模块含 mongo
- [x] 7.3 根目录遗留 TASK-01/02.md 已标注完成状态
- [x] 7.4 `openspec list` 激活变更仅剩真正待办（`fix-login-frontend`、`enrich-project-comments`、`enable-xxl-job-scheduling`、`enable-es-fulltext-search`、`implement-stp-interface-permission`、`sync-docs-to-current-stack`）；`fix-service-startup-errors` 已归档、`improve-comment-system` 标注暂缓
- [x] 7.5 通读根 CLAUDE.md 无指向已删除 `docs/` 的死链
- [x] 7.6 `openspec validate --change sync-docs-to-current-stack` 通过（skip_specs 合法）