# Change Proposal: fix-p1-backend-gateway-globalfilter

## 1. Why

- 当前 spring-cloud-gateway 的 TraceId/Path/Log 三个过滤器均为 `GatewayFilterFactory` 局部实现，**必须在每条路由的 filters 列表中手动绑定**（见 `application.yml` L64-L121，每条路由重复写 `- name: TraceId/Path/Log` 3 行），存在三大问题：
  1. **新增路由易遗漏**：开发者新增路由时若忘记写 3 行 filter 声明，该路由的请求将无 traceId、无网关请求日志、无 X-Gateway-Path 透传，排查链路断裂
  2. **WebSocket 路由已漏绑定**：`monitor-ws` WebSocket 路由（L115-L120）只绑定了 TraceId，缺失 Path 和 Log 两个过滤器，已属线上问题
  3. **YAML 冗余维护成本高**：5 条 HTTP 路由 × 3 行 filter = 15 行重复声明，未来新增路由继续堆砌
- **交叉依赖矩阵**：C-P1-02 属 D6-7「性能网关」里程碑（spec.md L646），当前已到 D6-7 交付窗口
- **红线合规**：SaAuthWebFilter（L41）已正确使用 `WebFilter + Ordered` 全局模式；本 Change 与该模式对齐

## 2. What Changes

### 2.1 新增 3 个 `GlobalFilter + Ordered` 全局过滤器（替换旧局部实现）

位置：`spring-cloud-alibaba/spring-cloud-gateway/src/main/java/com/xytang/gateway/filter/`

**(a) TraceIdGlobalFilter**
- `implements GlobalFilter, Ordered`
- `getOrder() = Ordered.HIGHEST_PRECEDENCE + 10`（所有过滤器最先执行，SaAuthWebFilter 已占 HIGHEST_PRECEDENCE）
- 逻辑：从请求头 `X-Trace-Id` 取；无则生成 UUID（去横杠）；`exchange.getAttributes().put("gateway.traceId", x)`；请求突变加 `X-Trace-Id` 头；响应加 `X-Trace-Id` 头；**MDC.put("traceId", x)**（订阅侧 `contextualWrite` + `doFinally` 清理）
- **0 @Autowired**，无注入

**(b) RequestLogGlobalFilter**
- `implements GlobalFilter, Ordered`
- `getOrder() = Ordered.HIGHEST_PRECEDENCE + 100`（在 TraceId 之后、鉴权之前）
- 逻辑：`System.nanoTime()` 记开始时间；`doFinally(signal)` 计算耗时；从 exchange attribute 取 traceId；记录 `method/path/remoteIp/statusCode/响应字节数`
- 日志格式：`[Gateway] method=GET path=/api/auth/login traceId=xxx status=200 durationMs=45 bytes=1024`
- 日志级别：INFO；4xx/5xx 打 WARN + 异常
- reactor Context 写 MDC（订阅侧 `contextualWrite`）

**(c) PathSanitizerGlobalFilter（可选增强，spec 隐含要求）**
- `implements GlobalFilter, Ordered`
- `getOrder() = Ordered.HIGHEST_PRECEDENCE + 5`（比 TraceId 还早，先规范路径）
- 逻辑：规范化路径（URI normalize 去掉 `../`、合并 `//`）；透传 `X-Gateway-Path` 头给下游；防止路径穿越白名单绕过
- 若路径被规范化，**重新构建 mutated request** 以规范化 path 为准

### 2.2 旧局部过滤器废弃

- 给 `TraceIdGatewayFilterFactory`、`LogGatewayFilterFactory`、`PathGatewayFilterFactory` 3 个类加 `@Deprecated` + 迁移注释，指向新 GlobalFilter 类
- 注释：`@deprecated 已迁移为全局 GlobalFilter，请使用 {@link TraceIdGlobalFilter}，2026-09-01 后删除`
- 不立即 delete 旧类，避免外部未查见的 RouteLocator 引用导致 NPE（留一个月缓冲）

### 2.3 清理 application.yml 路由级 filter 绑定

删除每条路由下重复的：
```yaml
filters:
  - name: TraceId
  - name: Path
  - name: Log
```
仅保留 `StripPrefix=2` 等路由差异化 filter

### 2.4 红线强制执行

- **0 @Autowired**：所有注入走 `@RequiredArgsConstructor final`（无 Bean 依赖的类可不加注入）
- **0 throw RuntimeException**：只捕获 WebExchange 相关异常映射
- **0 catch Exception|Throwable**：具体异常类型捕获（若需）

## 3. Capabilities

- **全路由 100% 覆盖**：GlobalFilter 自动对所有路由（含未来新增）生效，无遗漏风险
- **顺序可控**：Ordered 精确控制 PathSanitizer(+5) → TraceId(+10) → RequestLog(+100) → SaAuth(HIGHEST_PRECEDENCE) 的执行顺序
- **WebFlux MDC 正确**：通过 reactor `contextualWrite` 在订阅侧写入/清理 MDC，线程切换不丢失 traceId
- **零行为差异**：HTTP 请求 header 透传与旧实现完全一致（X-Trace-Id / X-Gateway-Path 语义不变）

## 4. Impact

- **部署影响**：仅 spring-cloud-gateway 模块，重启网关服务即可；common 等其他模块无变更
- **兼容性**：HTTP 响应头、下游请求头完全兼容旧实现；前端/下游服务零改动
- **性能**：GlobalFilter 跳过了 GatewayFilterFactory 为每条路由创建 filter 实例的开销，性能轻微提升
- **运维影响**：日志前缀统一为 `[Gateway]`，与 `[Redis] [Dubbo] [Auth]` 规范对齐，grep 更方便

## 5. Non-Goals

1. ❌ **不改造 SaAuthWebFilter**：已为全局 WebFilter，模式正确，保持不动
2. ❌ **不新增限流/熔断过滤器**：C-P2-05 范围，不越界
3. ❌ **不做 HTTP 请求 body 日志**：敏感数据风险，旧实现已禁止打印 body
4. ❌ **不替换 WebSocket 路由 StripPrefix 策略**：仅移除非差异化 filter，路由谓词与转发 URI 保持不变
