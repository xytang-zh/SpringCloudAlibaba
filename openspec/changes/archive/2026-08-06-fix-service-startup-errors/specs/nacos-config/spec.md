## ADDED Requirements

### Requirement: 服务级配置缺失可定位且可恢复

任一依赖数据源或 Sa-Token 的服务（auth/system/article/comment）的 Nacos 服务级配置 MUST 在其启动前存在且包含数据源、MyBatis-Plus、Sa-Token 配置；配置缺失时服务启动 MUST 失败（`UnsatisfiedDependencyException`），不得静默以空配置启动。gateway 服务级配置用于承载共享配置之外的服务级项。缺失配置 MUST 可通过 `nacos-config-bootstrap` 能力补齐。

#### Scenario: 服务级配置缺失时启动失败可定位
- **WHEN** system/article/comment 任一服务的 Nacos 服务级配置缺失并尝试启动
- **THEN** 启动日志明确报数据源/MyBatis/Sa-Token 相关 Bean 创建失败，且可通过补齐脚本恢复

#### Scenario: 补齐后服务可正常启动
- **WHEN** 执行补齐脚本后重启 system/article/comment
- **THEN** 服务成功初始化数据源并注册到 Nacos，不再报 `UnsatisfiedDependencyException`