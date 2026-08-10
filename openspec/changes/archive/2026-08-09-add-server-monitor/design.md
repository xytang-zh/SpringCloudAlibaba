## Context

背景见 proposal.md（Why）。现状约束：

- `spring-cloud-system` 已依赖 `spring-boot-starter-actuator` + `micrometer-registry-prometheus`，各服务可通过 `/actuator/prometheus` 暴露指标
- 前端 `Monitor.vue` 为占位页，`@sca/api` 已有 `monitor.ts` 的 `ServerStatus` 约定（nodeId/name/cpuUsage/memoryUsage/threadCount）
- 5 个微服务（gateway/auth/system/article/comment）注册于 Nacos，单机部署
- CLAUDE.md 前端红线：禁止轮询，实时刷新必须用 WebSocket；前端 ID 必须 string 接收
- 后端红线：构造器注入、具体异常、禁止 RuntimeException/catch Exception、禁止覆盖父 POM 版本

## Goals / Non-Goals

**Goals:**

- 在 `spring-cloud-system` 内实现「主机 + 应用」两层指标采集，不引入第三方监控组件
- 提供实时 WebSocket 推送、MySQL 历史曲线（1h/24h/7d）、阈值告警闭环
- 前端监控台三合一（实时大盘 / 历史曲线 / 告警），仅 ADMIN 可访问

**Non-Goals:**

- 不做多节点分布式主机监控、不接钉钉/webhook 通知、不引入 Spring Boot Admin / Prometheus / Grafana / SkyWalking
- 不做指标级精细权限（规则、指标不做按钮级细化，仅页面/接口 ADMIN 级）

## Decisions

### 主机指标采集：OSHI（单机）

- **选择**：引入 `oshi-core`，采集 system 服务所在本机 CPU/内存/磁盘/网络/线程
- **替代**：node_exporter + Prometheus、外部 agent —— 均需额外组件且与"学习向、内嵌"定位不符
- **取舍**：单机符合当前部署形态（5 服务同机），节点列表固定为本机 1 个节点

### 应用指标聚合：Nacos 发现 + Reactor WebClient 拉取

- **选择**：system 通过 Nacos `NamingService` 获取各服务实例地址，用 `WebClient` 拉取 `/actuator/prometheus`，解析 Prometheus 文本格式提取关键指标（JVM 堆内存、GC 次数、线程数、HTTP 请求数）
- **替代A**：Spring Boot Admin —— 引入 admin-server/admin-client 重组件，与自研监控台重叠
- **替代B**：RestTemplate —— 阻塞式，WebClient 更契合响应式且便于超时控制
- **取舍**：Prometheus 文本用轻量解析（按指标名正则提取常用的 `jvm_memory_used_bytes`、`jvm_gc_*`、`http_server_requests_*`），不引入完整 prometheus 客户端库

### 实时推送：Spring WebSocket（原生文本消息）

```
前端 Monitor.vue                 spring-cloud-system
    │  建立 WS 连接                  │
    │ ──wss://网关/ws/monitor────▶   │  WebSocketHandler
    │                               │      ▲
    │  每次采样完成后收到快照 JSON     │      │ 完成回调
    │ ◀────── 推送快照 ─────────────  │  MonitorSampler
                                       │ 每 10s 调度
```

- **选择**：`spring-boot-starter-websocket`，`TextWebSocketHandler` 管理会话，采样完成后广播最新快照
- **替代**：STOMP + SockJS —— 协议更重，学习向项目用原生 WS 更直观
- **网关**：`/ws/monitor` 代理到 system（复用现有 `/ws` 代理通道）

### 历史曲线：MySQL 时序化存储与降采样

- **选择**：`monitor_metric` 表按「node_key + metric_key + sample_time」索引；查询时按范围降采样（SQL 时间桶 `GROUP BY` 取均值），1h 精确点、24h/7d 桶聚合
- **替代**：TDengine / Prometheus TSDB —— 引入新存储组件，超出本期范围
- **保留**：采样 10s、保留 7 天，每日 `@Scheduled` 删除过期数据；采样间隔走配置 `monitor.sample.interval-ms`

### 阈值告警：内嵌规则引擎 + 落库

- **选择**：`monitor_alert_rule` 表存规则（metric_key + operator + threshold + level），采样后逐条比对，超阈值写 `monitor_alert`（状态 active），回落改 recovered
- **替代**：接入 Alertmanager —— 需引入外部组件
- **默认规则**：CPU>90%、内存>85%（可配置、可增删改）

### 模块组织与权限

- 新增 `com.xytang.system.monitor` 包：controller / service / entity / mapper / vo / dto / ws
- 接口统一 `R<T>` 返回；Controller 层 `@SaCheckRole("ADMIN")`
- Flyway 迁移脚本新增 3 张表至 `sca_system` 库

## Risks / Trade-offs

- [Prometheus 端点暴露到公网] → 各服务 `management.server.port` 保持内网，`/actuator/prometheus` 不授权公网访问；system 拉取走内网地址
- [WebClient 拉取卡住拖慢采样] → 每个请求设连接/响应超时（如 3s），失败实例标记离线不重试（下一次采样再试）
- [7 天采样数据量增长] → 每日清理 + 时间桶索引；指标值用 DECIMAL 存储控制体积（估算约 150 万行/7 天，学习规模可接受）
- [WebSocket 会话泄漏] → 连接关闭时从会话集合移除，组件卸载时前端主动 close
- [static 配置的 OSHI 在容器内读取受限] → 若后续容器化，OSHI 读 /proc 受限需改采集策略（本期仅本机裸部署，先不处理）

## Migration Plan

1. 父 POM 加 `oshi-core` 版本；`spring-cloud-system` 加 `spring-boot-starter-websocket`
2. Flyway 新增 `Vxxx__monitor_tables.sql`（3 张表 + 默认规则种子）
3. 各服务确认 `management.endpoints.web.exposure.include` 含 `prometheus`（configuration 变更）
4. 网关 `/ws/monitor` 路由到 system
5. 后端实现 → 前端 `@sca/api` 扩展 → `Monitor.vue` 改造 → dashboard 菜单加「服务器监控」
6. 回滚：删除监控依赖与 Flyway 脚本既有表，前端回退占位页

## Open Questions

- 无（关键分叉均已在与用户确认中定案：单机主机、Nacos+拉取、10s/7d、仅前端告警）