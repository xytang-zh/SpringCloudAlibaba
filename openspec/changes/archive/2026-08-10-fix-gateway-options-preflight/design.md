## Context

网关 `SaAuthWebFilter` 以 `Ordered.HIGHEST_PRECEDENCE`（`Integer.MIN_VALUE`）注册，是所有 `WebFilter` 中最早执行的，先于 `CorsConfig` 的 `CorsWebFilter`。它对所有请求调用 `StpUtil.checkLogin()`，但未区分 HTTP 方法。浏览器跨域预检（`OPTIONS`）按标准不携带 `Authorization` 头，因此非白名单路径的预检被直接返回 401，真实业务请求无法发出。开发环境经 Vite `server.proxy` 同源转发（`vue-web-ui/vite.config.ts`）未触发浏览器跨域，掩盖了问题；生产环境跨域直连网关时暴露。

当前过滤器链（相关部分）：

```
请求 → SaAuthWebFilter (order=MIN_VALUE) → ... → CorsWebFilter → 路由转发
```

## Goals / Non-Goals

**Goals:**

- 让 `OPTIONS` 预检请求不再被 `SaAuthWebFilter` 鉴权拦截，由 `CorsWebFilter` 正常返回 CORS 响应头。
- 保持"鉴权必须最先执行"的安全不变量（`SaAuthWebFilter` 仍为最高优先级）。
- 用 `WebTestClient` 测试固化该行为，防止回归。

**Non-Goals:**

- 不调整过滤器顺序（见 Decisions 中方案对比）。
- 不修改 `CorsConfig` 白名单与 CORS 响应策略。
- 不处理 Dubbo QoS 22222 冲突告警。

## Decisions

### Decision 1: 在 `SaAuthWebFilter` 入口放行 `OPTIONS` 请求（方案 A）

在 `filter()` 最前面增加方法判断：

```java
if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod())) {
    // 浏览器跨域预检请求：不携带 Authorization 头、无业务语义，直接放行，
    // 由链上 CorsWebFilter 负责追加 CORS 响应头（跳过鉴权，避免误返回 401）
    return chain.filter(exchange);
}
```

**备选方案对比：**

| 方案 | 做法 | 优点 | 缺点 | 结论 |
|------|------|------|------|------|
| A. 放行 OPTIONS | 鉴权过滤器内显式跳过 OPTIONS | 改动最小、零框架行为依赖、风险最低；业界（Spring Security/Sa-Token/Shiro）普遍做法 | 判断逻辑与鉴权职责轻微耦合 | ✅ 采用 |
| B. 调整顺序 | 调低 `SaAuthWebFilter` 的 order，让 `CorsWebFilter` 先处理预检 | 更符合"关注点分离" | 破坏"鉴权最先执行"不变量；依赖 `CorsWebFilter` 内部 order 数值与预检处理行为，框架升级有变化风险 | ❌ 拒绝 |
| C. 双保险 | A + B 同时做 | 防御纵深 | 冗余；B 带来的顺序隐患得不偿失 | ❌ 拒绝 |

**Reasoning**：`Ordered.HIGHEST_PRECEDENCE` 是刻意的安全设计（保证鉴权先于一切可能绕过的过滤器执行）。为修复一个分支行为去弱化主干不变量是"拆东墙补西墙"。方案 A 通过显式方法判断隔离预检，既不触碰安全不变量，又对框架行为零依赖，是企业级网关的通行做法。

### Decision 2: 放行后预检响应头由 `CorsWebFilter` 承担

`OPTIONS` 请求放行后沿过滤器链继续执行，最终到达 `CorsWebFilter`（`CorsConfig` 已配置 `allowedMethods` 含 `OPTIONS`、显式白名单、`allowCredentials=true`、`maxAge=3600`）。`CorsWebFilter` 检测到预检请求会直接返回 HTTP 200 并附加 CORS 响应头，无需本变更额外处理。

> 注意：本变更**不修改** `CorsConfig`。若未来 `CorsWebFilter` 因配置缺失未生效，预检将表现为无 CORS 头的 200，属另一独立问题。

## Risks / Trade-offs

- [放行 OPTIONS 是否开放额外攻击面] → 无实质风险：`OPTIONS` 无业务语义、不触发下游路由（网关预检不进入业务 `StripPrefix` 路由），且真实业务请求仍由 Token 校验保护。业界普遍接受此做法。
- [纯 `OPTIONS` 请求绕过鉴权的误解] → 需在代码注释明确"预检仅是浏览器探测，不携带凭据、不承载业务数据"，鉴权仍对真实请求（GET/POST/PUT/PATCH/DELETE）生效。
- [测试环境差异] → `WebTestClient` 测试需 mock 网关上下文（`SaReactorSyncHolder`），若测试组装复杂，可降级为对 `filter()` 入参方法判断的单元测试（详见 tasks.md）。

## Migration Plan

- 无数据库迁移、无配置迁移、无接口变更。
- 回滚：删除 `filter()` 中 OPTIONS 判断分支即可恢复原行为，属代码级一行回滚。