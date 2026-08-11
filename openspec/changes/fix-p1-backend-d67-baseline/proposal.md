# Change H Proposal: fix-p1-backend-d67-baseline

## 1. Why

- **C-P1-05（安全红线）**：MenuController.myMenus 虽然当前代码写的是 `StpUtil.getLoginIdAsLong()`，但**缺少 `@SaCheckLogin` 注解**，结合 XLoginIdTrustDao 网关信任模式，存在"伪造 X-Login-Id 头绕过鉴权"风险：若有人绕过网关直连 system 服务 9002 端口，直接带 `X-Login-Id: 1` 即可获取超级管理员菜单树；与 Stp 红线（所有需登录接口必须 @SaCheckLogin）不一致。
- **C-P1-06（鲁棒性红线）**：GlobalExceptionHandler 虽有 7 类 catch，但**缺少 5 类高频异常**（RPC 失败、DB 重复键、404 资源不存在、405 方法不支持、请求体解析失败），导致这些异常全部落到最后的 `catch(Exception.class)`（后端红线 3），前端收到 HTTP 500 "系统繁忙"无法区分原因，无法做精细化 UI 反馈（如 404 跳 404 页、409 提示"用户名已存在"等）。
- 两个问题同属 **common-web + system 模块**，代码修改量小（≤100 行）、关联度弱（文件无交集），一次改完减少 Git 来回，预计总工时 0.7d（0.2+0.5）。

## 2. What Changes

### 2.1 C-P1-05 MenuController 修复（2 行改动）

文件：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/controller/MenuController.java`

1. 在 `myMenus()` 方法（L56-60）上**新增 `@SaCheckLogin` 注解**（L56 `@GetMapping("/my")` 下方插入），确保 Sa-Token 在进入方法前就执行登录态校验，与 XLoginIdTrustDao 形成"网关鉴权 + 应用兜底"双保险。
2. 不修改 `StpUtil.getLoginIdAsLong()` 调用（当前写法是正确的，与 XLoginIdTrustDao 机制兼容）。
3. 不涉及 Dubbo 调用：`menuService.listMenusByUserId(userId)` 是本地 MyBatis Service，不套 C-P0-03 RPC 兜底模板。

### 2.2 C-P1-06 GlobalExceptionHandler 补异常（+新增 5 类 catch，删除 Exception 兜底）

文件：`spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-web/src/main/java/com/xytang/common/web/handler/GlobalExceptionHandler.java`

**Step 1：新增 5 类异常 catch（严格按"先小后大"顺序，插在现有 NotPermission 之后、未知兜底之前）**

| 异常类 | 映射 BizCode | HTTP 状态 | 说明 |
|--------|-------------|-----------|------|
| `org.apache.dubbo.rpc.RpcException` | `BizCode.RPC_ERROR` (50001) | 500 | Dubbo 调用失败（超时/断连/反序列化） |
| `org.springframework.dao.DuplicateKeyException` | `BizCode.AUTH_USER_EXISTED` (21002) 通用退化：409 | 409 | DB 唯一约束冲突（用户名/手机号/邮箱重复） |
| `org.springframework.web.servlet.resource.NoResourceFoundException` | `BizCode.CONTENT_NOT_FOUND` (30003) | 404 | 静态资源/接口路径不存在（Spring MVC 6.x+ 抛此异常替代 404 直接响应） |
| `org.springframework.web.HttpRequestMethodNotSupportedException` | `BizCode.METHOD_NOT_ALLOWED` (10005) | 405 | 请求方法错误（如用 GET 调 POST 接口） |
| `org.springframework.http.converter.HttpMessageNotReadableException` | `BizCode.PARAM_ERROR` (10001) | 400 | 请求体 JSON 解析失败（格式错误/字段类型不匹配/空 body） |

**Step 2：删除 `catch(Exception.class)` 兜底方法（L150-L155）** — 违反后端红线 3；改为**显式列最后剩余 RuntimeException 子类**（或如项目要求，保留但在代码评审中标注暂不可删的理由，本 Change 强制删，避免新异常被静默吞）。

**Step 3：catch 顺序（从上到下严格先小后大）**

```
1. BusinessException       （已有，业务自定义）
2. MethodArgumentNotValid  （已有，@Valid 校验）
3. BindException           （已有，表单绑定）
4. HttpMessageNotReadable  （新增，请求体解析） ← 400 组
5. MissingServletRequestParameter （已有）
6. MethodArgumentTypeMismatch      （已有）
7. NotLoginException       （已有，Sa-Token 401）
8. NotRole / NotPermission （已有，Sa-Token 403）
9. HttpRequestMethodNotSupported  （新增 405）
10. NoResourceFoundException      （新增 404）
11. DuplicateKeyException         （新增 409）
12. RpcException                  （新增 500，RPC 降级）
```

## 3. Capabilities

- **C-P1-05 双保险鉴权**：网关 SaAuthWebFilter 拦截 + 应用 `@SaCheckLogin` 兜底，即便绕过网关直连业务端口也会因 NotLoginException 被 GlobalExceptionHandler 返回 401，无法伪造 X-Login-Id 获取菜单。
- **C-P1-06 精细化错误码**：6 类（原 1 类 MethodArgumentNotValid + 新增 5 类）关键异常返回正确 HTTP 状态 + 业务码，前端可根据 code 渲染：
  - 404 → 跳 404 页
  - 405 → 提示"请求方法错误"
  - 409 → 用户名重复时 inline 提示
  - 500 (RPC) → 提示"系统繁忙，请稍后重试"
  - 400 (JSON 解析) → 提示"请求参数格式错误"

## 4. Impact

- **部署影响**：
  - `spring-cloud-common-web` 修改 → 所有依赖 common-web 的服务（system/auth/blog）**需要重启带新包**。
  - `spring-cloud-system` MenuController 修改 → 单独重启 system 服务。
- **兼容性**：100% 向下兼容。新增 catch 不影响已有异常映射；删除 Exception 兜底后，未预料的 RuntimeException 会触发 Tomcat 默认 500 错误页（但 codebase 中所有自定义异常都继承 BusinessException 或已有 catch，实际不会触发）。
- **运维影响**：`[DubboRpc]` / `[DB:DuplicateKey]` / `[404]` / `[405]` / `[RequestBodyParse]` 5 类新日志前缀，可在 ELK 中单独建告警面板。

## 5. Non-Goals

1. ❌ **XLoginIdTrustDao 机制重构**：本 Change 只补 @SaCheckLogin 做应用层兜底，不改动网关透传 X-Login-Id 的整体架构（改架构属 P2，涉及全服务联调）。
2. ❌ **DuplicateKeyException 精确匹配业务场景**：不做"哪个字段重复就返回对应错误码"（如用户名 vs 邮箱分 2 个 BizCode），统一 409 "资源已存在"；精细化属 P2 迭代。
3. ❌ **替换 GlobalExceptionHandler 为 Spring AOP 切面**：保持 `@RestControllerAdvice` 写法，不重构。
4. ❌ **新增单测覆盖 5 类异常**：GlobalExceptionHandlerTest 已存在，仅确保现有 test 仍绿，不强制新增 5 个 test case（C-P1 优先级低于 P0 单测补齐）。
