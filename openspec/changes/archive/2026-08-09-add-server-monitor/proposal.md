## Why

前端 `Monitor.vue`（服务器监控页）目前是接口约定先行的占位页，后端没有任何监控实现，`GET /api/monitor/servers` 返回空。作为一个企业级一体化管理平台，缺少对服务器主机、微服务实例、历史趋势与告警的可观测能力，运维侧无法感知系统健康状态。本次补全从「主机 → 应用 → 历史 → 告警」的完整监控链路。

## What Changes

- **后端 `spring-cloud-system` 新增监控模块**：
  - 主机层：引入 OSHI 采集本机 CPU/内存/磁盘/网络指标
  - 应用层：通过 Nacos 服务发现各微服务实例，HTTP 拉取 `/actuator/prometheus`（Reactor WebClient）解析 JVM/HTTP/健康指标
  - 定时采样：每 10s 采样一次，写入 MySQL `monitor_metric` 表，保留最近 7 天（每日清理过期数据）
  - 实时推送：后端定时采样后经 WebSocket 推送最新指标到前端（`/ws/monitor`）
  - 阈值告警：CPU>90%、内存>85% 等规则，超阈值产生告警记录落库
- **新增 MySQL 表**：`monitor_metric`（指标时序）、`monitor_alert`（告警记录）、`monitor_alert_rule`（告警规则）
- **新增 REST API**（`/api/system/monitor/**`，ADMIN 权限）：
  - `GET /servers` 实时主机+应用快照
  - `GET /metrics` 历史曲线（range=1h/24h/7d）
  - `GET /alerts` 分页告警列表
  - `GET/POST/PUT/DELETE /alert-rules` 告警规则管理
- **前端 `Monitor.vue` 改造**：实时大盘（WebSocket 刷新）+ 历史曲线（ECharts 1h/24h/7d）+ 告警列表；扩展 `@sca/api` 的 `monitor.ts` 类型与接口
- **权限**：监控页与相关接口仅 ADMIN 角色可见/可访问

## Capabilities

### New Capabilities

- `server-monitor`: 服务器监控能力面，覆盖主机指标采集、微服务应用指标聚合、历史曲线存储、实时推送、阈值告警与前端监控台

### Modified Capabilities

- `dashboard`: 菜单中「系统管理」下新增「服务器监控」入口，仅 ADMIN 角色可见（新增菜单项，不影响既有 dashboard 行为）

## Impact

- **后端**：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/`（新增 controller/service/entity/mapper/vo/dto、WebSocket 端点、定时采样 Job）
- **后端依赖**：父 POM `spring-cloud-alibaba/pom.xml` 新增 `oshi-core`（OSHI 主机采集）、`reactor-netty`（WebClient，若未随 WebFlux 引入）
- **数据库**：MySQL `sca_system` 库新增 3 张表（`monitor_metric` / `monitor_alert` / `monitor_alert_rule`），通过 Flyway 迁移脚本落地
- **基础设施**：5 个服务需开启/确认 Actuator 的 `prometheus` 端点暴露（`management.endpoints.web.exposure.include`）
- **前端**：`vue-web-ui/src/views/dashboard/Monitor.vue`、`vue-web-ui/packages/api/src/services/monitor.ts`、`vue-web-ui/src/api` 相关封装
- **网关**：`/api/monitor/**` 路由（若路径前缀归 system，实际走 `/api/system/monitor/**`）

## Non-goals

- 不做分布式多节点监控（仅采集 system 所在主机，本机单节点）
- 不引入 Spring Boot Admin / Prometheus / Grafana 等第三方监控组件
- 不做告警外部通知渠道（钉钉/企微 webhook），仅前端列表 + 页面内提示
- 不做操作日志、登录日志等日志监控（已有独立模块规划）
- 不做全链路调用追踪（Trace / SkyWalking）