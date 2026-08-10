## ADDED Requirements

### Requirement: 登录锁定状态落库

系统 SHALL 在登录风控命中锁定（连续失败达到阈值）时将锁定标记与锁定截止时间同步写入用户表（`fail_count` / `lock_until`），登录成功或解锁时 SHALL 清除并将失败计数归零；落库失败 SHALL 不得阻断登录流程（Redis 仍为判定依据）。

#### Scenario: 登录失败达阈值写入锁定

- **WHEN** 某账号连续登录失败达到锁定阈值
- **THEN** 该用户表的 `lock_until` 被写入锁定截止时间、`fail_count` 记录失败次数，用户管理页可展示该锁定时间

#### Scenario: 登录成功清除锁定记录

- **WHEN** 已锁定账号在锁定到期后成功登录
- **THEN** 系统清除该用户表的锁定标记与失败计数，`lock_until` 置空、`fail_count` 归零

#### Scenario: 管理端解锁同步清除

- **WHEN** 管理员在用户管理页对锁定用户执行解锁
- **THEN** 系统同时清除锁定标记与用户表 `lock_until` / `fail_count`