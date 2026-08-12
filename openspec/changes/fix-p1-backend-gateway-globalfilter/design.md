# Change Design: fix-p1-backend-gateway-globalfilter

## Context

1. **后端红线（openspec/config.yaml §1.0 + A-D Change 模板）**：
   - RedLine 1：0 `@Autowired` → GlobalFilter 若无需注入则不加，如需（如 ObjectMapper），使用 `@RequiredArgsConstructor final`
   - RedLine 2：0 `throw new RuntimeException(...)` → filter 异常只通过响应状态码体现，不抛 unchecked 中断 chain
   - RedLine 3：0 `catch(Exception|Throwable)` → 如必须捕获（WebFlux 响应写入失败），只 catch `IllegalStateException` 等具体异常

2. **现有过滤器现状（Grep + 文件确认）**：
   - `TraceIdGatewayFilterFactory`：局部，必须每条路由绑定；生成 UUID + 透传 X-Trace-Id + exchange attribute
   - `LogGatewayFilterFactory`：局部，必须每条路由绑定；[REQ] 前缀日志 + 慢请求 WARN
   - `PathGatewayFilterFactory`：局部，必须每条路由绑定；透传 X-Gateway-Path
   - `SaAuthWebFilter`：全局 WebFilter + Ordered.HIGHEST_PRECEDENCE，已正确（无需改）
   - `application.yml`：auth/system/article/comment/blog 5 条路由每条各绑 TraceId+Path+StripPrefix+Log 4 行，monitor-ws 只绑 TraceId（漏 Path/Log）

3. **WebFlux 响应式 MDC 约束**：ThreadLocal 在 reactor 线程切换（boundedElastic → Netty event loop）时会丢失，必须通过 `Mono.deferContextual` 读、`contextualWrite` 写、`doFinally` 清理

## Goals / Non-Goals

- **Goals**：
  - G1：新增 3 个 GlobalFilter 覆盖旧实现，所有路由自动生效（含未来新增路由）
  - G2：application.yml 所有路由下的 `name: TraceId/Path/Log` 声明全部删除，仅留差异化 filter
  - G3：3 个旧 GatewayFilterFactory 标记 @Deprecated 加迁移注释
  - G4：checkstyle 0 违规，`mvn -pl spring-cloud-gateway -am compile -DskipTests checkstyle:check -q` 通过
- **Non-Goals**：见 Proposal §5

## Decisions

### D1：使用 Spring Cloud Gateway `GlobalFilter`（非 WebFilter），对齐 SaAuth 模式但用 GLOBAL_FILTER 接口

- 理由：
  1. Spring Cloud Gateway 官方规范：路由级拦截 **SHALL** 用 `GlobalFilter` 而非通用 `WebFilter`，因为 GlobalFilter 执行于路由匹配之后、Netty RoutingFilter 之前，能拿到已匹配的 routeId 和 `ServerWebExchange.getAttributes()` 中路由级属性
  2. SaAuthWebFilter 用 WebFilter 是因为其**必须在路由匹配之前**执行（白名单路径跳过鉴权）；Trace/Log 需路由信息，GlobalFilter 更合适
- 结论：TraceIdGlobalFilter / RequestLogGlobalFilter / PathSanitizerGlobalFilter 全部 `implements GlobalFilter, Ordered`

### D2：Ordered 精确值（与 SaAuthWebFilter 无冲突，SaAuth 是 WebFilter 属不同链）

- **PathSanitizerGlobalFilter**：`Ordered.HIGHEST_PRECEDENCE + 5`
  - 最早执行，规范化路径后才能被所有后续 filter 正确读取（包括白名单匹配、TraceId 日志）
- **TraceIdGlobalFilter**：`Ordered.HIGHEST_PRECEDENCE + 10`
  - 路径规范化之后立即生成 traceId，确保后续所有 filter（含日志）能拿到 attribute 中的 traceId
- **RequestLogGlobalFilter**：`Ordered.HIGHEST_PRECEDENCE + 100`
  - TraceId 之后、业务逻辑之前开始计时；doFinally 结束计时保证覆盖下游调用全程

### D3：MDC 写入使用 reactor Context 传递 + doFinally 清理

- 代码骨架（TraceIdGlobalFilter 示例）：
```java
return chain.filter(exchange)
    .contextualWrite(ctx -> ctx.put("traceId", tid))
    .doFinally(signal -> MDC.remove("traceId"));
```
- 在 filter 方法开头 `MDC.put("traceId", tid)` 写入当前线程（订阅侧）；reactor Context 供下游操作需要时可读取；doFinally 保证任何结束信号（onComplete/onError/cancel）都清理

### D4：RequestLog 记录 6 字段 + 两档日志级别

- 必填字段：method / path / traceId（来自 exchange attribute）/ statusCode / durationMs / responseBytes
- 日志前缀：`[Gateway]` 与项目规范对齐
- 状态码规则：
  - 2xx / 3xx：INFO
  - 4xx / 5xx：WARN，附带 exchange 中若有 exception attribute 也打出
- 响应字节数：从 `exchange.getResponse().getHeaders().getContentLength()` 读，-1 记为 0

### D5：PathSanitizer 规范化策略

- 使用 `URI.create(rawPath).normalize().getPath()` 规范路径，覆盖：
  1. `//` → `/`（双斜杠合并）
  2. `./` → 去掉（当前目录标记）
  3. `../` → 正确回退（路径穿越白名单防护）
- 规范化后若与原 path 不同，mutate request 并将新 path 写入 X-Gateway-Path；相同则直接透传原值

## 关键代码骨架

```java
// 1. TraceIdGlobalFilter
@Slf4j
@Component
public class TraceIdGlobalFilter implements GlobalFilter, Ordered {
    public static final String TRACE_ID_ATTR = "gateway.traceId";
    private static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String traceId = exchange.getRequest().getHeaders().getFirst(HeaderConstants.X_TRACE_ID);
        if (!StringUtils.hasText(traceId)) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }
        final String tid = traceId;
        exchange.getAttributes().put(TRACE_ID_ATTR, tid);
        MDC.put("traceId", tid);
        ServerHttpRequest mutatedReq = exchange.getRequest().mutate()
                .header(HeaderConstants.X_TRACE_ID, tid).build();
        ServerWebExchange mutated = exchange.mutate().request(mutatedReq).build();
        mutated.getResponse().getHeaders().add(HeaderConstants.X_TRACE_ID, tid);
        return chain.filter(mutated)
                .contextualWrite(ctx -> ctx.put("traceId", tid))
                .doFinally(signal -> MDC.remove("traceId"));
    }
    @Override public int getOrder() { return ORDER; }
}

// 2. RequestLogGlobalFilter（类似结构，顺序 +100）
// 3. PathSanitizerGlobalFilter（类似结构，顺序 +5）
```

## 三章两拍验收

- **章 1 代码规范**：3 个新 GlobalFilter 均 `implements GlobalFilter, Ordered`，顺序值符合 D2，0 @Autowired，0 RuntimeException
- **章 2 YAML 清理**：application.yml 中所有 `name: TraceId / Path / Log` 行已删除，仅保留 `StripPrefix=2`
- **章 3 编译门禁**：`mvn -pl spring-cloud-gateway -am compile -DskipTests checkstyle:check -q` 退出码 0

- **两拍 curl 断言**：
  1. 拍 1：`curl -i http://localhost:8080/api/auth/captcha` → 响应头必须含 `X-Trace-Id`，网关 INFO 日志出现 `[Gateway] method=GET path=/api/auth/captcha`
  2. 拍 2：`curl -i http://localhost:8080/api/xyz/not-exist` → 响应头必须含 `X-Trace-Id`（即使 404），网关 WARN 日志打出 4xx 状态码，证明非匹配路由也被 GlobalFilter 覆盖
