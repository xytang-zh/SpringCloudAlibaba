## Purpose

定义服务端接入 MongoDB 的持久化行为契约：新增公共子模块承载 MongoDB 能力，操作日志、行为埋点、文章草稿箱三路数据分别写入 `sca_log` 库的 `operation_log`、`behavior_trace`、`article_draft` 集合，字段与 `mongodb-collections` 基础设施契约对齐。

## Requirements

### Requirement: MongoDB 公共能力子模块

项目 SHALL 提供承载 MongoDB 公共能力的子模块，提供连接配置、集合文档类型与读写封装供各业务服务复用；连接信息 SHALL 通过环境变量/配置注入，不硬编码；子模块 SHALL 通过自动装配开箱即用。

#### Scenario: 子模块可复用

- **WHEN** 某业务服务声明依赖该公共子模块并配置 MongoDB 连接
- **THEN** 该服务可直接使用集合读写能力，无需各自重复实现 MongoDB 连接与文档映射

#### Scenario: 连接配置可注入

- **WHEN** 检查 MongoDB 连接配置
- **THEN** 通过环境变量（如 `${MONGO_URI}`）提供，仓库中无明文连接串

### Requirement: 操作日志写入 MongoDB

标注操作日志的方法执行完成后，操作日志 SHALL 异步写入 `sca_log.operation_log` 集合，不阻塞业务请求；文档 SHALL 包含操作人、模块/动作、请求与参数摘要、结果、耗时、来源 IP 与时间戳，敏感参数 SHALL 脱敏后存储；`createTime` SHALL 建立索引。

#### Scenario: 操作日志落库

- **WHEN** 一个标注操作日志的接口被调用并正常返回
- **THEN** `operation_log` 集合出现一条文档，包含操作人、模块/动作、请求方法/URI、脱敏后的参数摘要、结果、耗时、IP 与 `createTime`

#### Scenario: 操作日志不阻塞业务

- **WHEN** 触发操作日志写入
- **THEN** 业务响应不被日志写入阻塞（异步写入），接口耗时不受日志链路显著影响

#### Scenario: 敏感参数脱敏

- **WHEN** 请求参数含密码、Token 等敏感信息
- **THEN** 存储的 `params` 字段中以脱敏形式呈现，不以明文落库

### Requirement: 行为埋点写入 MongoDB

登录、登出等关键用户行为 SHALL 写入 `sca_log.behavior_trace` 集合；文档 SHALL 包含用户、事件类型、页面/资源、扩展属性、IP 与时间戳；`eventType` 与 `createTime` SHALL 建立复合索引以支持行为分析。

#### Scenario: 登录事件埋点

- **WHEN** 用户完成登录
- **THEN** `behavior_trace` 集合写入一条事件类型为登录的埋点，包含用户、IP 与时间戳，可按事件类型与时间检索

### Requirement: 文章草稿箱落位 MongoDB

article 服务的草稿保存与读取 SHALL 使用 `sca_log.article_draft` 集合，不再以 `t_article` 表状态字段承载草稿；草稿 SHALL 按作者隔离，仅作者可见；文章发布时草稿 SHALL 回写 MySQL `t_article` 成为正式文章；`authorId` 与 `updateTime` SHALL 建立复合索引以支撑"我的草稿"列表。

#### Scenario: 草稿保存到 MongoDB

- **WHEN** 作者保存/自动保存文章草稿
- **THEN** 草稿写入 `article_draft` 集合，包含作者、标题、Markdown 原文、分类/标签与时间戳，`t_article` 表不产生 status=1 的草稿行

#### Scenario: 我的草稿按作者隔离

- **WHEN** 作者查询"我的草稿"
- **THEN** 仅返回该作者的草稿，其他作者草稿不可见，按更新时间倒序排列

#### Scenario: 草稿发布回写 MySQL

- **WHEN** 作者将草稿发布为正式文章
- **THEN** 草稿内容写入 `t_article` 成为 status=3 的正式文章，`article_draft` 中对应草稿按业务规则移除或标记已发布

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