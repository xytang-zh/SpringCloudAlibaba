## Purpose

定义服务端接入 XXL-JOB 分布式调度平台的契约：通过公共子模块提供执行器自动装配能力，system/article/comment 三服务注册为独立执行器，并落地 ES 增量补偿、文章阅读量回写、操作日志归档三个调度任务，明确任务的触发、重试与数据一致语义。

## ADDED Requirements

### Requirement: XXL-JOB 公共能力子模块

项目 SHALL 提供一个承载 XXL-JOB 公共能力的子模块，自动装配 `XxlJobSpringExecutor` 供各业务服务复用；执行器配置（Admin 地址、accessToken、appname、端口、日志路径）SHALL 通过环境变量/配置注入，不硬编码且不提交明文令牌；子模块 SHALL 通过 Spring Boot 自动装配开箱即用。

#### Scenario: 子模块开箱即用

- **WHEN** 某业务服务声明依赖该公共子模块并配置 `xxl.job.*` 属性
- **THEN** 服务启动时自动注册一个 XXL-JOB 执行器，无需各服务重复编写执行器配置类

#### Scenario: 配置可注入

- **WHEN** 检查执行器配置来源
- **THEN** 通过环境变量（如 `${XXL_JOB_ADMIN_ADDRESSES}`、`${XXL_JOB_ACCESS_TOKEN}`）提供，仓库代码与 Nacos 快照中无明文 accessToken 硬编码

### Requirement: 三服务执行器注册

system/article/comment 三个业务服务 SHALL 各自注册一个 XXL-JOB 执行器，appname 分别为 `sca-system`/`sca-article`/`sca-comment`，执行器端口分别为 10000/10011/10012（对应各自服务的固定调度端口）；服务启动后执行器 SHALL 自动注册到 Admin 且显示在线。

#### Scenario: 执行器自动注册在线

- **WHEN** system/article/comment 三服务启动并完成 XXL-JOB 执行器初始化
- **THEN** Admin 控制台执行器列表出现 `sca-system`/`sca-article`/`sca-comment` 三个在线执行器，注册方式为自动注册

#### Scenario: 端口与 appname 对齐

- **WHEN** 校验各服务执行器配置
- **THEN** `sca-system` 执行器端口为 10000、`sca-article` 为 10011、`sca-comment` 为 10012，appname 与服务名对应，无端口冲突

### Requirement: ES 增量补偿任务

article 服务 SHALL 提供 ES 增量补偿调度任务，消费 TASK-01 的 `es_sync_task` 本地消息表：扫描 `sync_status` 为待处理或失败且重试次数未达上限的记录，按业务类型与业务主键重新触达 ES 同步；成功 SHALL 将记录置为成功，失败 SHALL 增加重试计数并记录失败原因；达到重试上限 SHALL 记录人工处理标记且不阻塞任务；关联表不存在时任务 SHALL 可跳过而不报错（容忍 TASK-01 未落地）。

#### Scenario: 补偿扫描重试失败项

- **WHEN** 补偿任务被 XXL-JOB 触发，`es_sync_task` 表存在且含 `sync_status` 为待处理或失败、`retry_count < 5`、到达下次重试时间的记录
- **THEN** 逐条按 `biz_type`/`biz_id` 重新同步 ES，成功记录置 `sync_status=1`，失败记录 `retry_count+1`、`sync_status=2` 并写入 `last_error`

#### Scenario: 重试达上限不阻塞

- **WHEN** 某记录重试次数达到上限仍失败
- **THEN** 该记录保留失败状态并记录人工处理标记，任务继续处理其余记录，整体任务结果不因此失败

#### Scenario: 表不存在时任务跳过

- **WHEN** 补偿任务触发且 `es_sync_task` 表不存在（TASK-01 未落地）
- **THEN** 任务检测到表缺失后跳过执行并记录提示，不抛异常导致任务失败

### Requirement: 文章阅读量 Redis 缓冲回写

article 服务的文章阅读量计数 SHALL 以 Redis 缓冲为主：阅读事件 SHALL 对 `article:views:{id}` 执行自增，不直写数据库；文章详情 SHALL 返回 Redis 缓冲值与 MySQL 落库值合并后的阅读量口径；XXL-JOB 回写任务 SHALL 定时将 Redis 增量批量回写至数据库 `t_article.views`，回写 SHALL 使用安全遍历方式并防止同一文章并发重复回写。

#### Scenario: 阅读请求只增 Redis

- **WHEN** 用户访问文章详情触发阅读计数
- **THEN** Redis 中 `article:views:{id}` 计数自增，MySQL `t_article` 的 `views` 列不同步即时变更

#### Scenario: 详情返回合并口径

- **WHEN** 查询文章详情
- **THEN** 返回的阅读量为 Redis 缓冲增量与 MySQL 已落库值之和，口径一致

#### Scenario: 定时回写落库

- **WHEN** 回写任务被 XXL-JOB 触发
- **THEN** 通过安全遍历（如 `SCAN`）收集 Redis 中 `article:views:*` 的增量并批量 `UPDATE t_article SET views = views + delta`，处理完成后按规则清理或冲减 Redis 计数，期间同一文章不因并发触发重复回写

### Requirement: 操作日志按月归档

system 服务 SHALL 提供操作日志归档调度任务：将 `sca_log.operation_log` 集合中 `createTime` 早于上月的数据按月归档至 MySQL `sca_system` 冷表 `biz_operation_log_YYYYMM`（字段对齐操作日志契约）；归档 SHALL 按"先写入冷表、再删除源文档"的顺序执行，冷表 SHALL 记录 MongoDB 文档标识以实现幂等；归档后 SHALL 提供冷表分页查询能力作为消费方。

#### Scenario: 旧日志归档至冷表

- **WHEN** 归档任务被 XXL-JOB 触发，`operation_log` 集合存在 `createTime` 早于上月的数据
- **THEN** 分页拉取这些文档并按创建时间对应的月份写入 `biz_operation_log_YYYYMM` 冷表，每条记录含源 MongoDB 文档标识

#### Scenario: 先插后删防丢数据

- **WHEN** 文档成功写入冷表后
- **THEN** 才删除 `operation_log` 集合中对应源文档，同批次可重跑且不产生重复归档（依据源文档标识幂等）

#### Scenario: 冷表有消费查询

- **WHEN** 需要查询历史操作日志
- **THEN** 可通过 system 服务提供的冷表分页查询接口按条件检索归档数据，证明冷表有实际消费方