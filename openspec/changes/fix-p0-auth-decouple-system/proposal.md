## Why

基准提交后，**C-P0-01 Auth 服务直连 System 库跨库 JOIN** 仍是 P0 级架构违规：

### 问题：专库专用被破坏，未来服务无法独立演进

- **AuthUserMapper.java** 存在两条跨库 SQL（见 [spec.md § C-P0-01](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/spec.md#c-p0-01)）：
  1. `selectRoleCodesByUserId`：跨库 JOIN `system_user` + `system_role` 查用户角色编码
  2. `selectUserRoleId`：直接读 `system_role` 表取默认「user」角色 ID
- 注册接口依赖该 SQL 获取默认角色 ID 写入 auth_user；登录接口依赖该 SQL 查用户角色编码注入 Sa-Token 会话
- 专库专用原则被破坏：auth 数据源本应只操作 `auth` 库，却直连 `system` 库表；未来分库分表/服务迁移时 auth 与 system 耦合死无法独立演进
- 若 Auth 项目 POM 中直接依赖 `spring-cloud-system` jar，进一步加剧编译期耦合

## What Changes

### 1. common-dubbo UserRpcService 接口扩展（非破坏性，加默认方法空实现）
- 新增 `Result<List<String>> getRoleCodesByUserId(Long userId)` → 默认方法返回 `R.ok(List.of())`
- 新增 `Result<Long> getDefaultUserRoleId()` → 默认方法返回 `R.ok(null)`
- System 服务 Provider 侧 `UserRpcServiceImpl` 加 `@DubboService(version = "1.0.0")` 实现真实逻辑
  - `getRoleCodesByUserId`：迁移原 AuthUserMapper.selectRoleCodesByUserId 的跨库 JOIN SQL 到 System 侧
  - `getDefaultUserRoleId`：迁移原 AuthUserMapper.selectUserRoleId SQL 到 System 侧

### 2. Auth 服务改造（Mapper 删跨库 SQL → Service 换 Dubbo 调用）
- **删除** AuthUserMapper 中 `selectRoleCodesByUserId` 与 `selectUserRoleId` 两条跨库 SQL 方法及对应 XML
- **AuthServiceImpl.register()**：
  - 注入 `@DubboReference(version="1.0.0", check=false, timeout=3000) UserRpcService`
  - 原 `authUserMapper.selectUserRoleId()` → 改为 RPC 调用 + Caffeine 本地缓存 1h（避免每次注册 RPC）
  - RPC 失败：catch RpcException → 抛业务异常「系统繁忙稍后重试」+ 事务回滚（不写半条数据）
- **AuthServiceImpl.login()** 与 StpInterfaceImpl（若有）：
  - 原 `authUserMapper.selectRoleCodesByUserId(userId)` → 改为 RPC 调用
  - RPC 失败：catch RpcException → 降级为空角色列表（普通用户权限），登录不中断
- **Auth 项目 pom.xml**：
  - 立即删除对 `spring-cloud-system` 的任何直接依赖（若存在）
  - 确保仅依赖 `spring-cloud-common-dubbo` + `spring-cloud-common-sa-token`，不依赖 system 服务 jar

### 3. 复用 C-P0-03 Dubbo 兜底模板（强制对齐）
- 每条 @DubboReference 都带 `version="1.0.0"` + `check=false` + `timeout=3000`
- 每条 RPC 调用都必须 try-catch `RpcException`（**只 catch RpcException，不扩大到 RuntimeException**）
- 失败后日志 WARN 级别 + 明确降级语义（不空吞异常）

## Capabilities

### Modified Capabilities
- `auth-register`（用户注册）：注册时默认角色 ID 改为 Dubbo RPC 获取 + 本地 Caffeine 缓存 1h；RPC 失败抛明确业务码不 500
- `auth-login`（用户登录）：登录后 Sa-Token 会话角色编码改为 Dubbo RPC 获取；System 宕机时降级为空角色仍可登录
- `db-boundary`（专库专用）：Auth 数据源 MySQL general log 验证无任何 `system_*` 表 SQL

## Impact

| 模块 | 文件 | 变更统计（预估） |
|------|------|-----------------|
| spring-cloud-common-dubbo | `UserRpcService` 接口加 2 个默认方法 | ~15 行（加 @SuppressWarnings） |
| spring-cloud-system | `UserRpcServiceImpl` 实现 2 个方法 + 迁移 SQL | ~50 行 |
| spring-cloud-auth | `AuthUserMapper` 删 2 条跨库 SQL 方法 + XML | -30 行 |
| spring-cloud-auth | `AuthServiceImpl`：register/login 改 Dubbo + 缓存 + 兜底 | ~80 行 |
| spring-cloud-auth | `pom.xml` 删除 spring-cloud-system 依赖（若有） | -5~10 行 |

- 数据库 Schema：无变更
- Nacos 配置：确认 Auth 数据源仅保留 auth 库
- ES：无变更

## Non-goals
- 不做 Auth 数据源与 System 数据源的跨库事务（注册场景 RPC 失败直接回滚，不写半条）
- 不引入二级缓存架构（Caffeine 本地缓存默认角色 ID 足够，P0 不做 Redis 分布式缓存）
- 不实现 Dubbo Sentinel 熔断限流（后续 P1 稳定性增强）
- 不改 common-dubbo 中 UserRpcService 现有 4 个接口签名（加默认方法保持兼容，不破坏 C-P0-03 既有用例）
