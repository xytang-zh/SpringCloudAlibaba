## ADDED Requirements

### Requirement: 操作日志按月归档

`operation_log` 集合 SHALL 支持按月归档的消费行为：保留既有写入能力的同时，新增"旧日志定期归档至 MySQL 冷表并删除源文档"的动作；归档按"先插后删"顺序执行，冷表记录源 MongoDB 文档标识实现幂等，防止重复归档与数据丢失。

#### Scenario: 旧文档归档落冷表

- **WHEN** 归档任务触发且 `operation_log` 存在创建时间早于归档截止线的文档
- **THEN** 文档按创建时间对应月份归档至 MySQL 冷表 `biz_operation_log_YYYYMM`，字段对齐操作日志契约，并记录源 MongoDB 文档标识

#### Scenario: 归档后清理源文档

- **WHEN** 文档已成功写入冷表
- **THEN** `operation_log` 集合中对应源文档被删除，且同一 MongoDB 文档标识不会重复归档（幂等）

#### Scenario: 归档不丢失数据

- **WHEN** 归档过程中写入冷表失败
- **THEN** 对应源 MongoDB 文档保留不被删除，批次可重跑直至成功，不产生数据丢失