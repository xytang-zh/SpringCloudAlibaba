# 后端状态字段枚举化与文本含义统一

## Why

当前后端所有状态类字段以 `Integer`（数据库 `SMALLINT`）承载，含义全靠 SQL 注释与散落的魔法数字约定（如 `system_user.status` 1=待激活 2=正常 3=禁用 4=锁定 5=已删除），存在三类问题：1) 代码可读性差，魔法数字散落各处，改值易漏、无编译期检查；2) 前端拿不到字段值的文本含义，表格/下拉框需前端硬编码映射，前后端约定割裂；3) 数字码与业务语义割裂，跨服务、跨端理解成本高。通过统一的枚举化改造（Java 枚举 + 字符型存储 + 文本字段），可让状态字段具备强类型、可读性与全链路文本一致性。

## What Changes

- **BREAKING**：业务枚举字段（`status`/`visible`/`sync_status` 等）由 `Integer`（数据库 `SMALLINT`）改为 Java 枚举类型（数据库 `VARCHAR` 字符码），枚举统一模板：`code`（`@EnumValue` 标注，存库值）+ `desc`（文本含义）。
- **BREAKING**：数据库字段类型变更 `SMALLINT → VARCHAR`：`system_user.status`、`system_role.status`、`system_menu.visible`、`system_menu.status`、`system_monitor_alert.status`、`blog_article.status`（MySQL）、`blog_comment.status`（PG）、`blog_es_sync_task.sync_status`。
- 新增枚举定义规范：跨服务通用枚举放 `com.xytang.common.core.enums`，业务专属枚举放各服务 `enums` 包；`@EnumValue` 标注存库 code，`desc` 携带中文文本含义。
- **不做**：逻辑删除字段 `deleted` 不枚举化（MyBatis-Plus `logic-delete-field` 机制字段，保持数字 0/1，前端不可见）。
- 所有含枚举字段的 VO 出参冗余 `xxxText` 字段（如 `status` + `statusText`），由枚举 `.getDesc()` 填充，前端直接渲染，无需硬编码映射。
- 新增枚举元数据接口 `GET /api/system/enums`，返回全部业务枚举的 `{code, label}` 列表，供前端下拉框/筛选动态渲染。
- 前端类型定义同步：`@sca/types` 中相关 VO 增加 `xxxText`，页面展示层改用文本字段，筛选/下拉框改用枚举元数据接口。

## Capabilities

### New Capabilities
- `enum-field-convention`: 业务枚举字段规范——Java 枚举（`code`+`desc`）、`@EnumValue` 字符码存储、数据库 `VARCHAR`、VO 冗余文本字段、枚举元数据接口。

### Modified Capabilities
- `db-schema-convention`: 枚举字段存储类型由 `SMALLINT` 改为 `VARCHAR` 字符码，字段注释规范同步更新（注明字符码取值而非数字）。

## Impact

- 后端：`spring-cloud-common-core`（新增公共枚举包 `com.xytang.common.core.enums`）、`spring-cloud-system`（`User`/`Role`/`Menu`/`MonitorAlert` 实体与 VO、新增枚举元数据接口）、`spring-cloud-auth`（`AuthUser` 只读字段适配）、`spring-cloud-blog`（`Article`/`Comment`/`EsSyncTask` 实体与 VO）。
- 数据库：`script/sql/mysql/04-sca-system-tables.sql`、`05-sca-blog-tables.sql`、`script/sql/postgres/01-spring-cloud-blog.sql`、种子数据 `07-sca-seed.sql`。
- 前端：`vue-web-ui/src`（用户/角色/菜单/文章/评论管理页）、`@sca/types`（VO 类型）、`@sca/api`（枚举元数据请求）。
- 文档：`openspec/specs/db-schema-convention` 需求更新；本变更新增 `enum-field-convention` 规格。

## Non-goals

- 不枚举化逻辑删除字段 `deleted`/`del_flag`（MyBatis-Plus `@TableLogic` 机制字段，保持数字 0/1）。
- 不枚举化纯数值字段（`views`/`likes`/`favorites`/`comments`/`sort`/`count` 等计数与排序字段）。
- 不引入数据库字典表（本变更采用「枚举 `desc` + VO 冗余文本」轻量方案，字典表留作后续扩展）。
- 不处理跨服务 Dubbo RPC 枚举序列化兼容（各服务枚举独立定义名单，设计阶段明确边界与风险）。
- 不改动登录/认证逻辑本身，仅适配 `AuthUser` 只读字段类型映射。