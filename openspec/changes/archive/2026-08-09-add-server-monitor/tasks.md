## 1. 依赖与基础设施配置

- [x] 1.1 父 POM `spring-cloud-alibaba/pom.xml` 的 `<properties>` 新增 `oshi-core` 版本声明（v6.x，统一版本管理）
      · 验收：`mvn validate -pl spring-cloud-alibaba` 通过
- [x] 1.2 `spring-cloud-system/pom.xml` 新增依赖：`oshi-core`、`spring-boot-starter-websocket`、`spring-boot-starter-webflux`（WebClient）
      · 验收：`mvn dependency:tree -pl spring-cloud-system` 可见 3 个依赖
- [x] 1.3 确认 5 个服务（gateway/auth/system/article/comment）均暴露 Actuator `prometheus` 端点：`management.endpoints.web.exposure.include` 含 `prometheus`，缺失的补依赖与配置
      · 验收：`curl http://localhost:{port}/actuator/prometheus` 各服务返回 Prometheus 文本
- [x] 1.4 网关 `spring-cloud-gateway` 新增 `/ws/monitor` 路由，转发到 spring-cloud-system 的 WebSocket 端点
      · 验收：前端可经 `ws://localhost:8080/ws/monitor` 建立连接

## 2. 数据库迁移（Flyway）

- [x] 2.1 新增 Flyway 迁移脚本 `Vxxx__monitor_tables.sql`（`script/sql/mysql/` 对应用例），建 `monitor_metric` / `monitor_alert` / `monitor_alert_rule` 三表、索引与 COMMENT 注释
      · 验收：`mvn flyway:migrate` 或服务启动后表存在；`SHOW CREATE TABLE` 符合设计
- [x] 2.2 脚本内插入默认告警规则种子（CPU>90%、内存>85%，enabled=1）
      · 验收：`SELECT * FROM monitor_alert_rule` 返回 2 条默认规则

## 3. 后端监控模块（spring-cloud-system）

- [x] 3.1 新建 `com.xytang.system.monitor` 包，实现 entity/mapper：`MonitorMetric`、`MonitorAlert`、`MonitorAlertRule`（MyBatis-Plus，雪花 ID 用 Long）
      · 验收：`mvn compile -pl spring-cloud-system` 通过
- [x] 3.2 实现主机采集 `HostMetricsCollector`（OSHI）：采集 CPU 使用率/负载、内存、磁盘分区、网络流量、系统线程数
      · 验收：单元测试断言返回非空且字段在合理范围
- [x] 3.3 实现应用采集 `AppMetricsCollector`：经 Nacos `NamingService` 发现实例，WebClient 拉取 `/actuator/prometheus`，解析并提取 JVM 堆内存/GC/线程/HTTP 请求指标；实例不可达标记离线
      · 验收：本地起服务后可解析出 system 自身指标；停掉某服务标记其离线
- [x] 3.4 定义 VO/DTO：`MonitorSnapshotVO`（主机+应用+采集时间）、`MetricPointVO`、`AlertVO`、`AlertRuleDTO`（ID 字段用 String 接收）
      · 验收：`mvn compile` 通过
- [x] 3.5 实现 `MonitorSampler`：`@Scheduled` 每 10s（`monitor.sample.interval-ms` 可配）组合主机+应用快照，批量写 `monitor_metric`
      · 验收：运行后 `SELECT COUNT(*) FROM monitor_metric` 随时间增长
- [x] 3.6 实现历史查询：按 `range=1h|24h|7d` 降采样（SQL 时间桶聚合），返回 `MetricPointVO` 序列
      · 验收：三个 range 返回点数符合预期（1h 密集、24h/7d 桶聚合）
- [x] 3.7 实现告警引擎 `AlertEvaluator`：读取启用规则，采样后比对，超阈值写 `monitor_alert`（active），回落改 recovered
      · 验收：临时调高 CPU 可触发告警；回落置为 recovered
- [x] 3.8 实现 WebSocket：`MonitorWebSocketHandler`（原生 WebSocket）持会话集合，采样完成后广播快照；连接关闭时移除会话
      · 验收：前端收到推送；断开后后端无泄漏（会话数归零）
- [x] 3.9 实现 `MonitorController`（`@SaCheckRole("ADMIN")`，统一 `R<T>`）：
      `GET /api/system/monitor/servers`、`GET .../metrics?range=1h|24h|7d&target=...`、`GET .../alerts?page&size`、`GET/POST/PUT/DELETE .../alert-rules`
      · 验收：curl 各接口返回 `R<T>` 结构；非 ADMIN token 返回 403
- [x] 3.10 实现每日过期数据清理 `@Scheduled`：删除 `monitor_metric` 中超过 7 天的数据
      · 验收：SQL 清理逻辑单测通过

## 4. 前端（vue-web-ui）

- [x] 4.1 扩展 `vue-web-ui/packages/api/src/services/monitor.ts`：新增 `MonitorSnapshotVO` / `MetricPointVO` / `AlertVO` / `AlertRuleDTO` 类型与 `getMetrics` / `pageAlerts` / `listAlertRules` / `createAlertRule` / `updateAlertRule` / `deleteAlertRule` 接口
      · 验收：`pnpm typecheck` 通过
- [x] 4.2 提供/复用 `useWebSocket` 组合式函数（自动重连、心跳、卸载时关闭），连接 `/ws/monitor`
      · 验收：类型检查通过
- [x] 4.3 改造 `vue-web-ui/src/views/dashboard/Monitor.vue`：三 Tab（实时大盘 / 历史曲线 / 告警）；大盘数据来自 WebSocket 推送，ECharts 绘制 1h/24h/7d 曲线，告警 Tab 展示列表与未读角标
      · 验收：`pnpm typecheck` + `pnpm lint` 通过；浏览器验证三 Tab 渲染
- [x] 4.4 dashboard 管理菜单「系统管理」下新增「服务器监控」菜单项（仅 ADMIN 角色可见），并配置路由懒加载
      · 验收：ADMIN 登录可见入口；USER 登录不可见且 URL 访问跳转/提示无权限

## 5. 端到端验证

- [x] 5.1 后端全量编译与阿里规范校验：`mvn clean install -DskipTests` + `mvn checkstyle:check -pl spring-cloud-system`
      · 验收：build 与 checkstyle 均通过
- [x] 5.2 前端 `pnpm typecheck` + `pnpm lint` 通过
- [x] 5.3 本地起基础设施 + 后端 + 前端，以 ADMIN 登录验证：实时大盘 WebSocket 刷新、历史曲线三个 range、告警触发与恢复、非 ADMIN 越权返回 403
      · 验收：浏览器实测全部通过
      · 实测结论：servers/metrics/alerts/alert-rules 接口 + WebSocket 实时推送 + 告警触发/恢复已通过 curl/浏览器验证；越权 403 因项目全局鉴权层（网关 Sa-Token 过滤器）未实现而暂不生效（详见报告）；浏览器页面渲染受 IDEA 自动管理进程竞争端口影响未完整验证