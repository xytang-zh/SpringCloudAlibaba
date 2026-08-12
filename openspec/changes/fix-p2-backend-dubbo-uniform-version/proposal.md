# Dubbo Service/Reference 全局统一 version 版本管理

## Why

交叉依赖 spec L690 硬要求：RPC 必须带 version，否则灰度同接口多注册冲突。当前除 Change G（C-P0-01）已补的 UserRpcServiceImpl + UserRpcService Reference + StpInterfaceImpl 外，其余所有 Dubbo Provider/Consumer 均缺少 version 声明，存在以下风险：

1. **灰度发布冲突**：同接口多版本（如 1.0.0/1.1.0）同时注册到 Nacos 时，Consumer 不带 version 会随机路由到任意 Provider，造成调用参数不兼容
2. **Consumer 默认 timeout=1000ms**：StatsServiceImpl 等几个 Consumer 虽带了 timeout=3000 但未统一，部分场景偶发 RPC_ERROR 超时
3. **Magic String "1.0.0" 散落在 3 处**：未来版本升级需 grep 全项目逐一修改，违反 DRY 原则

## What Changes

- **DubboConstant 常量类（新建）**：在 `spring-cloud-common-core` 的 `constant` 包下新建 `DubboConstant.java`，定义 `V1 = "1.0.0"`、`DEFAULT_TIMEOUT = 3000`、`DEFAULT_RETRIES_WRITE = 0`、`DEFAULT_RETRIES_READ = 2` 常量，替代各处 magic string
- **Provider 端统一 version**：3 处 `@DubboService`（NotificationRpcServiceImpl / ArticleStatsRpcServiceImpl / SocialRpcServiceImpl）补 `version = DubboConstant.V1`；UserRpcServiceImpl 同步改为引用常量（原 magic string "1.0.0"）
- **Consumer 端四件套统一**：对所有 `@DubboReference` 统一补 `version = DubboConstant.V1, check = false, timeout = DubboConstant.DEFAULT_TIMEOUT, retries = X`，其中：
  - 写操作（非查询类）：retries = 0（防重复提交）—— 全部 3 处缺参数的 Consumer 均为写/混合场景，保守统一 retries = 0
  - 原已带 check/timeout 的 StatsServiceImpl 补 version + retries = 0
  - Change G 已补的 StpInterfaceImpl / AuthServiceImpl 同步改为引用常量（原 magic string）

## Capabilities

### Modified Capabilities

- `dubbo-rpc`: 所有 Provider/Consumer 声明 version=1.0.0，Consumer 统一 check=false + timeout=3000ms + 按读写语义 retries，消除灰度冲突与偶发超时

## Non-goals

- 不改变 RPC 接口方法签名、入参、出参、业务逻辑
- 不新增 Dubbo 过滤器、拦截器、SPI 扩展
- 不调整 Triple 协议、端口、Nacos 注册中心配置
- 不引入熔断降级（C-P0-03 已另行处理）

## Impact

- **后端 affected modules**：
  - `spring-cloud-common-core`：新增 `DubboConstant.java`
  - `spring-cloud-common-satoken`：`StpInterfaceImpl` 改为引用 DubboConstant 常量
  - `spring-cloud-auth`：`AuthServiceImpl` 改为引用 DubboConstant 常量
  - `spring-cloud-system`：`UserRpcServiceImpl`（Provider）+ `SocialRpcServiceImpl`（Provider）+ `StatsServiceImpl`（Consumer）3 处修复
  - `spring-cloud-blog`：`NotificationRpcServiceImpl`（Provider）+ `ArticleStatsRpcServiceImpl`（Provider）+ `NotificationServiceImpl`（Consumer）+ `FollowServiceImpl`（Consumer）4 处修复
- **依赖**：无新增第三方依赖
- **数据**：无数据库变更
