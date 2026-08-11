## Purpose

定义系统管理服务启动时对超级管理员 `root` 账号的兜底重置行为：保证学习环境每次启动后 `root / Abcd1234` 凭据确定可登录，账号状态、角色与 Redis 侧风控状态一致收敛，并在控制台输出账号与明文密码便于取用。

## ADDED Requirements

### Requirement: 启动时兜底保存或更新超级管理员账号

`spring-cloud-system` 服务启动完成后，系统 SHALL 按用户名 `root` 检查超级管理员账号是否存在：存在则更新该记录，不存在则插入新记录（保存或更新语义）。

#### Scenario: 数据库已存在 root 账号

- **WHEN** 服务启动执行启动兜底逻辑且 `system_user` 中已存在用户名为 `root` 的记录
- **THEN** 该记录被更新而非新建，`root` 记录总数保持为 1

#### Scenario: 数据库不存在 root 账号

- **WHEN** 服务启动执行启动兜底逻辑且 `system_user` 中不存在用户名为 `root` 的记录
- **THEN** 系统插入一条新的 `root` 账号记录

### Requirement: 超级管理员账号字段收敛

启动兜底逻辑 MUST 将 `root` 账号的下列字段收敛为确定值：密码为明文 `Abcd1234` 的 Argon2id 哈希；账号状态为正常；角色为超级管理员（`super_admin`）；逻辑删除标记为未删除；登录失败计数清零、锁定截止时间置空。

#### Scenario: root 密码/状态/角色曾被改动

- **WHEN** 服务启动前 `root` 的密码、状态或角色被修改（如密码被改、状态被禁用/锁定、角色被调整）
- **THEN** 启动兜底逻辑将该账号密码重置为 `Abcd1234` 的 Argon2id 哈希、状态置为正常、角色置为 `super_admin`

#### Scenario: root 账号被逻辑删除

- **WHEN** 服务启动前 `root` 记录的逻辑删除标记为已删除
- **THEN** 启动兜底逻辑将其逻辑删除标记归零，恢复为可登录记录

### Requirement: Redis 侧登录风控状态同步

启动兜底逻辑 MUST 同步清除 Redis 中 `root` 账号的登录风控状态：登录锁定标记与登录失败计数，确保 MySQL 侧状态与 Redis 侧状态一致。

#### Scenario: Redis 残留 root 锁定/失败标记

- **WHEN** Redis 中存在 `root` 的登录锁定标记或登录失败计数记录
- **THEN** 启动兜底逻辑删除上述 Redis Key，`root` 登录不再被风控拦截

### Requirement: 控制台输出超级管理员凭据

服务启动执行兜底逻辑后 SHALL 在控制台输出 `root` 账号与明文密码 `Abcd1234`，供学习者直接取用；该输出为学习场景的明确授权例外，仅限本启动初始化逻辑。

#### Scenario: 启动完成后查看控制台日志

- **WHEN** 服务启动完成且兜底逻辑执行成功
- **THEN** 控制台日志包含用户名 `root` 与明文密码 `Abcd1234` 的提示信息

#### Scenario: 兜底逻辑执行失败

- **WHEN** 启动兜底逻辑执行出现异常（如数据库/Redis 不可用）
- **THEN** 系统记录错误日志并终止启动兜底流程，不影响服务进程退出（由启动器异常语义决定）