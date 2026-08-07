# TASK-04：文档一致性同步 + OpenSpec 收尾

> 状态：待执行（规划文档）
> 前置：建议在 TASK-01/02/03 验收后执行（依赖最终技术栈状态，避免文档写了又改）
> 关联：TASK-01（新增 ES）、TASK-02（新增 XXL-JOB）、TASK-03（新增 UserRpcService）
> OpenSpec change 建议名：可并入各任务文档同步，或独立 `sync-docs-to-current-stack`（skip_specs 类型，纯文档）

---

## 一、做什么（目标）

把项目内所有"技术栈基线 / 模块结构 / 存储布局"文档同步到实际状态，并收尾遗留的 OpenSpec 变更：

1. **根 CLAUDE.md**：§3 技术栈表补 MongoDB / Elasticsearch / XXL-JOB / PostgreSQL；§2 结构、§5 端口表核对。
2. **spring-cloud-alibaba/CLAUDE.md**：§3.2"计划引入"移除已落地的 ES/Mongo；§2/§5/§17 补 `common-mongo`；§17 映射表补 Mongo/XXL-JOB。
3. **spring-cloud-common/CLAUDE.md**：子模块数 6→7（补 mongo）；§6.2 自动装配状态更新（mongo 已启用 imports）。
4. **spring-cloud-services/CLAUDE.md**：存储布局反映"文章留 MySQL、评论落 PG、日志/草稿落 MongoDB"。
5. **根目录遗留 TASK-01/02.md**：状态更新或移入 `todolist/` 统一管理。
6. **OpenSpec 收尾**：`fix-service-startup-errors` 变更归档（修正 proposal 中过时 SQL 路径）；确认 `improve-comment-system` 状态。

## 二、为什么（背景与动机）

| 问题 | 影响 |
|------|------|
| 根 CLAUDE.md §3 技术栈表缺 MongoDB/ES/XXL-JOB/PG | AI 助手与技术栈基线对不上，后续做技术选型会**漏掉已部署的中间件**，或把 ES/Mongo 当"未引入"处理 |
| `spring-cloud-alibaba/CLAUDE.md` §3.2 仍把 ES 8.15+/Mongo 7.0+ 列为"计划引入" | 实际已部署 8.19.19 / mongo:8，误导后续版本决策 |
| `spring-cloud-common/CLAUDE.md` 写"6 个子模块" | 实际 7 个（新增 common-mongo），结构文档与代码不符 |
| 根目录 `TASK-01/02.md` 是上一轮规划草稿 | 已完成部分未标注，易被误当成"待办"；与 `todolist/` 新任务文档并存混乱 |
| `fix-service-startup-errors` 任务全勾但未归档 | OpenSpec 激活变更列表垃圾堆积；proposal 中 SQL 路径是旧 `docker/compose/init/...`，实际已迁移到 `script/sql/mysql/03-nacos-config.sql` |

> 本项目定位是"学习向、注释详尽"，CLAUDE.md 是 AI 助手唯一权威规范源，过时文档会直接导致下游产出错误代码。

## 三、怎么做（逐文件列改动）

### 3.1 根 `CLAUDE.md`

1. **§3 技术栈表**新增 4 行（与 §5.3 端口表、实际 compose 版本对齐）：

   | 类别 | 技术 | 版本 | 用途 |
   |------|------|------|------|
   | 数据库 | PostgreSQL | 18 | 评论库（JSONB/窗口函数/CHECK） |
   | 文档库 | MongoDB | mongo:8 | 操作日志/行为埋点/文章草稿箱 |
   | 全文检索 | Elasticsearch | 8.19.19（含 ik 8.19.19） | 文章+评论全文检索索引 |
   | 任务调度 | XXL-JOB | 3.4.2 | ES 增量同步/阅读量回写/日志归档 |

2. **§2 顶层结构**：`spring-cloud-common` 括号注"6 个子模块"改为"7 个子模块"或删数量表述（避免再漂移）。
3. **§5.3 基础设施端口表**：核对 MongoDB 版本标注（现写 7.0+，改为 8）、ES 9200/9300、XXL-JOB 8099 已存在则确认无误。
4. **§6.1 后端聚合工程**：确认 common 子模块索引描述含 mongo。
5. **§10 设计文档索引**：`docs/` 目录已删除（git status 显示大量 D），若确认不再恢复，删除该索引段或改为指向 `openspec/specs/` 与 `todolist/`。

### 3.2 `spring-cloud-alibaba/CLAUDE.md`

1. **§3.2 计划引入表**：删除已落地的 ElasticSearch 8.15+、MongoDB 7.0+ 行（实际 8.19.19 / mongo:8）；保留 KingbaseES/达梦/MinIO/RabbitMQ/Prometheus 等未落地项，并注明"未落地"。
2. **§2 顶层模块结构**：`spring-cloud-common` 下补 `spring-cloud-common-mongo`（日志/埋点/草稿箱）。
3. **§5 包命名规范**：`com.xytang.common` 下补 `mongo` 包（`spring-cloud-common-mongo`）。
4. **§17 技术栈→模块映射表**：补两行：
   - MongoDB（操作日志/行为埋点/草稿箱）→ `spring-cloud-common-mongo`
   - Elasticsearch / XXL-JOB → 按 TASK-01/02 落地结果标注归属（article/comment / common-xxljob）
5. **§11.4 配置初始化**：核对 `03-nacos-config.sql` 覆盖 data_id 数量（现 11 个），如 TASK-01/02 加了配置则更新描述。

### 3.3 `spring-cloud-common/CLAUDE.md`

1. **§1/§2 子模块数量**：6 → 7，补 `spring-cloud-common-mongo`（职责：MongoTemplate 自动装配 + 三集合文档 + `MongoLogWriter`）。
2. **§3 子模块清单表**：加一行 mongo（代码状态 ✅ 完整，含 `AutoConfiguration.imports`）。
3. **§6.2 自动装配规范**："当前均未声明 imports"已过时（mongo 已声明），改为"mongo 已启用，其余子模块按需补充"。
4. **§5 公共能力→业务模块依赖映射**：补 auth/article 依赖 mongo 的行。

### 3.4 `spring-cloud-services/CLAUDE.md`

1. 存储布局段：明确"文章/分类/标签/计数 → MySQL `sca_system`；评论 → PostgreSQL `sca_comment`；操作日志/行为埋点/草稿 → MongoDB `sca_log`"。
2. 若 TASK-01/02 落地，补 ES 检索与 XXL-JOB 任务的归属说明。

### 3.5 根目录遗留 `TASK-01-flyway-enable.md` / `TASK-02-tech-stack-implementation.md`

- 两文件主体已完成（TASK-01 全部、TASK-02 模块 A/B），模块 C/D 已拆到 `todolist/01`、`todolist/02`。
- 处理：头部加"✅ 已完成"状态标注，或 `git mv` 到 `todolist/archive/` 归档。**不要**直接删除（保留历史决策依据）。

### 3.6 OpenSpec 收尾

1. **`fix-service-startup-errors` 归档**：
   - `proposal.md` 中 `docker/compose/init/sql/zz-nacos-config.sql` 路径改为实际的 `script/sql/mysql/03-nacos-config.sql`（与其他变更路径一致）。
   - 确认 tasks.md 全部 `[x]` 后归档：`openspec archive --change fix-service-startup-errors`（或按本项目惯例 `git mv` 到 `openspec/changes/archive/`）。
2. **`improve-comment-system`**：确认状态——若本次不做（用户已定"评论增强后续"），在该 change 头部注明"暂缓，待技术栈任务完成后另开会话"，避免误执行。
3. **主 specs 同步**：如 TASK-01/02/03 有 delta spec 合并，`openspec validate` 通过后确保 `openspec/specs/` 与主文档一致。

## 四、验收标准

1. 根/后端/公共/服务 4 份 CLAUDE.md 中，技术栈版本与实际 compose/父 POM 完全一致（无"计划引入已落地的 ES/Mongo"描述）。
2. `spring-cloud-common` 所有文档显示 7 个子模块，含 mongo。
3. 根目录不再有状态不明的 `TASK-01/02.md`（已标注或归档）。
4. `openspec list` 激活变更只剩真正待办（`improve-comment-system` 标注暂缓）；`fix-service-startup-errors` 已归档。
5. 通读根 CLAUDE.md 无指向已删除 `docs/` 的死链。

## 五、涉及文件清单

```
CLAUDE.md                                                            （根）
spring-cloud-alibaba/CLAUDE.md
spring-cloud-alibaba/spring-cloud-common/CLAUDE.md
spring-cloud-alibaba/spring-cloud-services/CLAUDE.md
TASK-01-flyway-enable.md / TASK-02-tech-stack-implementation.md      （标注/归档）
openspec/changes/fix-service-startup-errors/proposal.md              （路径修正）
openspec/changes/fix-service-startup-errors/tasks.md                 （确认全勾）
openspec/changes/improve-comment-system/proposal.md                  （头部标注暂缓）
```

## 六、OpenSpec change 建议

- 纯文档变更，建议 `skip_specs: true`（如 `enrich-project-comments` 先例），tasks.md 按本文档 3.x 逐条勾选。
- 若想留痕，可定义 capability `module-docs` 的 delta（技术栈表/模块结构 enhancement）。