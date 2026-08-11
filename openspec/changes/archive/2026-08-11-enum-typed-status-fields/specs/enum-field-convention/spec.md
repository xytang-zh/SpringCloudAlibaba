## Purpose

定义 sca-fullstack-lab 业务枚举字段的规范：业务状态/枚举字段以 Java 枚举表达并携带稳定字符码与文本含义，数据库以 VARCHAR 字符码存储，出参冗余文本字段并提供枚举元数据接口，使前后端对枚举取值与文本达成单一事实来源，消除魔法数字与硬编码映射。

## ADDED Requirements

### Requirement: 业务枚举字段 Java 枚举化

系统 SHALL 用 Java 枚举承载业务状态/枚举字段（如 `status`、`visible`、`sync_status`），禁止使用 `Integer`/`Boolean` 与散落魔法数字表达可枚举状态。每个业务枚举 SHALL 包含两个必备字段：`code`（`@EnumValue` 标注，为存库值）与 `desc`（中文文本含义，如「待激活」「正常」）。枚举 `name` SHALL 仅作 Java 内部标识，不作为对外契约。

#### Scenario: 实体字段为枚举类型

- **WHEN** 检查任一含业务枚举字段的实体（如 `User.status`、`Menu.visible`、`Article.status`）
- **THEN** 字段类型为对应 Java 枚举，而非 `Integer`，且不存在无 `desc` 的枚举常量

#### Scenario: 存库值为稳定的 code

- **WHEN** 后端将枚举字段写入数据库或从数据库读出
- **THEN** 传输与存储的值为枚举 `code`（MyBatis-Plus `@EnumValue` 自动双向映射），而非枚举 `name` 或展示文本

### Requirement: 枚举字段数据库字符码存储

含枚举字段的数据库列 SHALL 使用 `VARCHAR` 字符码存储，禁止 `SMALLINT`/`TINYINT` 数字。存储值 SHALL 为稳定的字符串码（如 `NORMAL`/`DISABLE`/`PENDING`），该码 SHALL 不随 Java 枚举 `name` 改名或展示文本调整而变化，保证存量数据兼容。

#### Scenario: 列类型为 VARCHAR

- **WHEN** 检查含枚举字段的表结构（如 `system_user.status`、`system_menu.visible`、`blog_article.status`、`blog_es_sync_task.sync_status`）
- **THEN** 对应列为 `VARCHAR` 字符类型，且列注释列出全部字符码取值与含义

#### Scenario: 字符码稳定不漂移

- **WHEN** 调整枚举展示文本（`desc`）或 Java 标识符（`name`）
- **THEN** 调整 `desc` 不影响已存字符码数据；调整 `name`/`code` 视为破坏性变更，必须配套数据迁移脚本，禁止静默变更存量数据

### Requirement: 逻辑删除字段不枚举化

逻辑删除字段（`deleted`/`del_flag`）SHALL 保持 MyBatis-Plus `logic-delete-field` 机制字段属性，使用数字 `0`（未删）/`1`（已删）表达，不作为业务枚举类型，不提供文本含义字段。对逻辑删除数据的前端展示需求 SHALL 由业务查询语义自然排除，不依赖该字段文本。

#### Scenario: 逻辑删除字段保持数字

- **WHEN** 检查含逻辑删除字段的实体（如 `User.deleted`、`Article.deleted`）
- **THEN** 字段保持 `@TableLogic` 数字类型，未被替换为枚举，且 Nacos 全局 `logic-delete-field: deleted` 配置继续生效

### Requirement: 出参 VO 冗余枚举文本字段

含枚举字段的业务出参 VO SHALL 为每个枚举字段冗余一个 `xxxText` 字段（如 `status` 对应 `statusText`、`visible` 对应 `visibleText`），其值 SHALL 为该枚举的 `desc` 中文文本。前端 SHALL 直接展示 `xxxText`，不自行维护值到文本的映射表。

#### Scenario: VO 返回文本字段

- **WHEN** 前端请求含枚举字段的列表或详情接口（如用户列表 `status`）
- **THEN** 出参同时包含枚举码（`status`）与文本（`statusText`），`statusText` 为对应中文含义，前端可直接渲染

### Requirement: 枚举元数据接口

系统 SHALL 提供枚举元数据接口（如 `GET /api/system/enums`），返回全部业务枚举的 `{type, code, label}` 列表，其中 `type` 为枚举类型标识、`code` 为存库字符码、`label` 为该码的中文文本。前端下拉框、筛选器 SHALL 通过该接口动态获取可选项，禁止硬编码枚举列表。

#### Scenario: 前端获取枚举元数据

- **WHEN** 前端需要渲染某状态下拉框（如用户状态筛选）
- **THEN** 调用枚举元数据接口获取对应 `type` 的 `{code, label}` 列表，下拉选项与后端存库值一致