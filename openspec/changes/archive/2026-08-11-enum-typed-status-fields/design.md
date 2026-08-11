## Context

现状：实体层以 `Integer`（`User.status`、`Menu.visible`、`Article.status` 等）承载业务枚举，数据库列为 `SMALLINT`，含义全靠 SQL 注释（如 `04-sca-system-tables.sql` 中 status「1=待激活 2=正常 3=禁用 4=锁定 5=已删除」），魔法数字散落 Service 层。MyBatis-Plus 已全局配置 `logic-delete-field: deleted`（`03-nacos-config.sql`），`deleted` 是框架机制字段。已有 `MenuType` 用 `@EnumValue` 字符串枚举的先例（`menu_type` 列存 `DIRECTORY`/`MENU`/`BUTTON`）。Jackson 已全局将 `Long` 序列化为 `String`。前端 `@sca/types` 中 VO 无文本字段，页面硬编码状态映射。动机见 proposal.md。

## Goals / Non-Goals

**Goals:**
- 建立统一业务枚举模板：`code`（`@EnumValue`，存库字符码）+ `desc`（中文文本）。
- 数据库枚举列由 `SMALLINT` → `VARCHAR(32)`，一次 DDL + 数据转换迁移。
- 前端通过 VO 冗余 `xxxText` 与枚举元数据接口获取文本，消除硬编码映射。
- 逻辑删除字段保持 `@TableLogic` 数字机制，不参与枚举化。

**Non-Goals:**
- 不枚举化纯数值/计数/排序字段（`views`/`likes`/`sort`/`count` 等）。
- 不引入数据库字典表（枚举 `desc` + VO 冗余文本为本变更方案，字典表留作扩展）。
- 不改造跨服务 Dubbo RPC 的枚举序列化（DTO 一律用 code 字符串，见决策 7）。
- 不调整认证/登录逻辑，仅适配 `AuthUser` 只读字段映射。

## Decisions

### 决策 1：存库字符码 = 枚举 name（SCREAMING_SNAKE 语义码）

选型对比：

| 方案 | 可读性 | 迁移成本 | 稳定性 | 结论 |
|------|--------|---------|--------|------|
| 数字短码（`"1"`~`"5"`） | 差（仍需注释） | 最低（无需转换） | 高 | 不选：语义弱，学习价值低 |
| 独立英文 code（`ACTIVATED`）≠ name | 好 | 中（需转换） | 高 | 可选，但增加维护面 |
| **name 即码（`TO_BE_ACTIVATED`）** | 最好 | 中（需一次转换脚本） | 中（改名即破坏） | **选用** |

**选择**：`code` 与枚举 `name` 取同一 SCREAMING_SNAKE 值存储（如 `system_user.status` 存 `TO_BE_ACTIVATED`/`NORMAL`/`DISABLE`/`LOCK`/`DELETED`）。理由：可读性最强、数据库直查即可理解、与已有 `MenuType` 先例一致、枚举名一般稳定。**枚举改名被定义为破坏性变更，必须配套数据迁移脚本，禁止静默改名**。列宽取 `VARCHAR(32)`。

```java
public enum UserStatus {
    TO_BE_ACTIVATED("TO_BE_ACTIVATED", "待激活"),
    NORMAL("NORMAL", "正常"),
    DISABLE("DISABLE", "禁用"),
    LOCK("LOCK", "锁定"),
    DELETED("DELETED", "已删除");

    @EnumValue
    private final String code;
    private final String desc;
    // 构造器 + getCode()/getDesc()
}
```

### 决策 2：VO 冗余 `xxxText`，而非全局 Jackson 枚举序列化

选型对比：
- **全局 `ObjectMapper` 枚举序列化**（枚举 → `{code, label}`）：侵入全量枚举（含 `BizCode` 错误码、`LoginTypeEnum` 等非业务展示枚举），破坏现有响应契约，影响面大。
- **每 VO 手动冗余字段**：显式、可控、只影响需展示文本的业务 VO。

**选择**：手工在 VO 中为每个枚举字段冗余 `xxxText`（`status` + `statusText`），Service 层用 `status.getDesc()` 填充。实体枚举字段经 Jackson 输出时默认输出 `name`，故**实体枚举不直接进响应体**，一律经 VO 转换。

### 决策 3：文本来源用枚举 `desc`，不引字典表

学习项目轻量优先：文本硬编码在枚举 `desc`，随代码发布。字典表（可动态改文案、多语言）作为未来扩展点，不在此变更引入。代价是改文案需发版，可接受。

### 决策 4：逻辑删除字段不枚举化

`deleted`/`del_flag` 是 MyBatis-Plus `@TableLogic` 机制字段：1) 框架不支持枚举类型逻辑删除字段；2) 前端永远查不到逻辑删除数据，无文本展示需求。保持数字 `0/1`，Nacos 全局 `logic-delete-field: deleted` 配置不变。

### 决策 5：CommonStatus 放 system 服务，业务枚举留在各服务

```
com.xytang.system.enums.CommonStatus       NORMAL("NORMAL","正常") / DISABLE("DISABLE","禁用")
                                           → system_role.status、system_menu.status 复用
com.xytang.system.enums.UserStatus         5 态（待激活/正常/禁用/锁定/已删除）→ system_user.status
com.xytang.system.enums.MenuVisible        SHOW("SHOW","显示") / HIDE("HIDE","隐藏") → system_menu.visible
com.xytang.system.enums.AlertStatus        ACTIVE("ACTIVE","告警中") / RECOVERED("RECOVERED","已恢复")
com.xytang.auth.enums.UserStatus           5 态（code 与 system 一致，auth 只读判断用）
com.xytang.blog.enums.ArticleStatus        DRAFT/PENDING/PUBLISHED/REJECTED（草稿/待审核/已发布/已驳回）
com.xytang.blog.enums.CommentStatus        PENDING/APPROVED/REJECTED/DELETED（待审核/已审核/已驳回/已删除）
com.xytang.blog.enums.SyncStatus           PENDING/SUCCESS/FAILED（待同步/已同步/同步失败）
```

**位置修正**：`CommonStatus` 不放 `spring-cloud-common-core`——common-core 为纯 POJO 模块，禁止引入 MyBatis 依赖，而通用枚举映射需要 `@EnumValue` 注解（来自 mybatis-plus-annotation）。本例「启用/禁用」两态仅 system 服务使用（role/menu），故 `CommonStatus` 直接放 system 服务 `enums` 包并加 `@EnumValue`。auth 服务不依赖 system 模块，自建同 code 的 `UserStatus`（仅登录判断用），code 与 system 完全一致，避免跨服务枚举序列化耦合。

### 决策 6：枚举元数据接口按服务自治提供

由于业务枚举分布在各服务 classpath（`ArticleStatus` 等位于 blog 服务，system 服务无法直接引用），枚举元数据接口按服务自治提供，前端按页面归属服务调用：

```
GET /api/system/enums   → system 服务枚举：UserStatus/CommonStatus/MenuVisible/AlertStatus
GET /api/blog/enums     → blog 服务枚举：ArticleStatus/CommentStatus/SyncStatus
→ { code:200, data: [
    { type:"UserStatus", code:"NORMAL",     label:"正常" },
    { type:"UserStatus", code:"DISABLE",    label:"禁用" },
    { type:"ArticleStatus", code:"PUBLISHED", label:"已发布" },
    ...
  ] }
```

实现：各服务枚举通过一个手动注册表（统一接口 + `@Component` 收集）暴露，本服务 Controller 聚合返回。前端下拉框/筛选器按 `type` 过滤使用。覆盖范围：各服务「需前端展示」的业务枚举；`LoginTypeEnum`/`DeviceTypeEnum` 等非业务展示枚举不纳入。

### 决策 7：跨服务 Dubbo 边界

枚举不进入 Dubbo DTO 字段类型（如 `UserRpcService` 返回的 DTO 中 `status` 用 `String` code），避免两端枚举定义不一致导致反序列化失败。RPC 层统一传 code 字符串，消费端自行映射。

## 迁移流程

```
┌────────────┐   ┌────────────┐   ┌────────────────┐   ┌──────────────┐
│ 新增枚举类 │ → │ 实体改枚举 │ → │ VO 冗余 xxxText │ → │ SQL 改 VARCHAR│
│ (common+svc)│   │ +Service 适配│   │ +枚举元数据接口 │   │ +数据转换脚本 │
└────────────┘   └────────────┘   └────────────────┘   └──────────────┘
                                                              │
                                      ┌────────────┐   ┌──────▼───────┐
                                      │ 前端类型适配 │ ← │ 种子数据更新  │
                                      │ xxxText 渲染│   │ 并行执行迁移  │
                                      └────────────┘   └──────────────┘
```

DDL + 数据转换（以 `system_user.status` 为例）：

```sql
ALTER TABLE system_user MODIFY status VARCHAR(32);
UPDATE system_user SET status = CASE status
    WHEN '1' THEN 'TO_BE_ACTIVATED' WHEN '2' THEN 'NORMAL'
    WHEN '3' THEN 'DISABLE' WHEN '4' THEN 'LOCK' WHEN '5' THEN 'DELETED'
END;
```

## Risks / Trade-offs

- [枚举改名使存量数据失效] → 规范改名 = BREAKING + 强制迁移脚本；code 与 name 解耦留作未来演进。
- [Jackson 实体枚举默认输出 name] → 实体枚举不直接进响应体，一律经 VO 转换；出参枚举载体为 `String`。
- [跨服务状态语义漂移（如 blog 与 system 的 status 定义不同）] → 业务枚举按服务独立定义，注释对齐取语义；不跨服务复用。
- [SQL 脚本 / Nacos 配置快照 / 代码三者不同步] → 同步更新 `script/sql/mysql/*.sql`、`script/sql/postgres/*.sql` 与 `03-nacos-config.sql` 快照。
- [`CommonStatus` 被多服务共用时，错误码/其他枚举误配 `@EnumValue`] → 仅 `CommonStatus` 加 `@EnumValue`，其余枚举显式声明存储值，Review 把关。

## Open Questions

无。枚举清单、存储策略、前端取文本方式均已在本文档确定，不影响 spec 与任务拆解。