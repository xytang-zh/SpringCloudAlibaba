## MODIFIED Requirements

### Requirement: 字段注释与枚举可读

所有表字段 SHALL 具有清晰字段注释；枚举字段（`status`、`visible`、`event_type`、`msg_type`、`sync_status` 等）SHALL 以 `VARCHAR` 字符码存储，并在注释中列出全部字符码取值与含义，禁止无注释的枚举，禁止以数字魔法值表达可枚举状态。

#### Scenario: 枚举注释完整

- **WHEN** 检查任一含枚举字段的表（如 `system_user.status`、`system_menu.visible`、`blog_message.event_type`）
- **THEN** 字段注释包含字符码取值枚举（如 status「NORMAL=正常 DISABLE=禁用」），无需查询代码即可理解取值含义

#### Scenario: 枚举字段为字符码类型

- **WHEN** 检查含枚举字段的列类型
- **THEN** 对应列为 `VARCHAR` 字符类型而非 `SMALLINT`/`TINYINT`，且列注释中的取值与代码枚举 `code` 一致