# Change H Design: fix-p1-backend-d67-baseline

## Context

1. **后端三条红线强制对齐**
   - RedLine 1：0 @Autowired → 两个文件都已是 `@RequiredArgsConstructor` final 注入，不违反。
   - RedLine 2：0 throw new RuntimeException → MenuController 无 throw；GlobalExceptionHandler 只 catch 不 throw，符合。
   - RedLine 3：**0 catch(Exception|Throwable)** → 当前 GlobalExceptionHandler L150 `catch(Exception.class)` 违反，本 Change 强制删除。

2. **C-P1-05 风险链路确认**
   - 入口：`curl -H "X-Login-Id: 1" http://localhost:9002/api/menus/my`（绕过网关直连 system 服务 9002）
   - 现状：XLoginIdTrustDao 激活（`sa-token.token-name=X-Login-Id`）→ StpUtil.getLoginIdAsLong() 直接返回 header 值 1 → 返回超级管理员菜单树，**无任何应用层校验**
   - 修复后：方法上加 `@SaCheckLogin` → Sa-Token 切面先触发 → 调用 `StpUtil.checkLogin()` → **若 X-Login-Id 为空或 Sa-Token 会话无效，抛 NotLoginException，被 GlobalExceptionHandler 统一返回 401**
   - 注意：加 `@SaCheckLogin` 与 XLoginIdTrustDao 不冲突：网关已透传有效 X-Login-Id 时，checkLogin() 直接通过；绕过网关无 X-Login-Id 时，checkLogin() 抛 NotLogin。

3. **C-P1-06 异常类 import 依赖确认**
   - RpcException：需在 `spring-cloud-common-web/pom.xml` 确认是否引入 dubbo 依赖（若没有，用 fully qualified name 或加 `<optional>true</optional>` 依赖）。先 grep pom。
   - DuplicateKeyException：Spring DAO，`spring-boot-starter-jdbc` 传递依赖，已存在。
   - NoResourceFoundException：Spring MVC 6.1+，`spring-webmvc` 中，已存在。
   - HttpRequestMethodNotSupportedException：Spring Web，已存在。
   - HttpMessageNotReadableException：Spring Web，已存在。

## Goals / Non-Goals

- Goals：
  - G1（C-P1-05）：MenuController.myMenus 加 `@SaCheckLogin`，绕过网关直连 curl 断言返回 401。
  - G2（C-P1-06）：5 类新增异常 catch 全部命中正确 BizCode+HTTP 状态，**无 catch(Exception|Throwable)**。
  - G3：mvn compile + checkstyle 通过，无新魔法值。
- Non-Goals：见 Proposal §5。

## Decisions

### D1：C-P1-05 只加 @SaCheckLogin，不改 StpUtil.getLoginIdAsLong()

- 理由：当前调用写法是正确的 Sa-Token API，与 XLoginIdTrustDao 的"网关信任模式"兼容；加注解是做应用层的防御性编程兜底，不替换已有的 header 信任链（替换需要网关 + 全服务联调，不在 C-P1 范围）。

### D2：DuplicateKeyException 映射 409 通用"资源已存在"，不做数据库 error code 解析

- 理由：MySQL 的 DuplicateKeyException 含具体字段，但解析 `(idx_username)` / `(idx_email)` 需要 SQL 错误码正则，不同 DB（PostgreSQL/MySQL）格式不同；当前业务代码（AuthServiceImpl L124、FollowServiceImpl L84、CommentServiceImpl L212、ArticleServiceImpl L609/L642）都是在 Service 层自行 catch DuplicateKeyException 转业务异常，所以 GlobalExceptionHandler 的 409 只是兜底，不会被高频触发。

### D3：删除 catch(Exception.class) 前做"未覆盖异常"扫描

- 列出 codebase 中可能抛但未 catch 的 RuntimeException 子类：
  - `NullPointerException` → 编码规范避免，触发即代码 bug，返回 500 默认页合理。
  - `IllegalArgumentException` → 开发期错误，同上。
  - `ClassCastException` / `IndexOutOfBoundsException` → 同上。
  这些属于代码 Bug，不应该被 GlobalExceptionHandler 包装为业务 R.fail()，直接 500 即可，便于第一时间暴露问题。

### D4：common-web 加 Dubbo 依赖为 `<optional>true</optional>`

- 若 `spring-cloud-common-web/pom.xml` 无 dubbo 依赖，加：
  ```xml
  <dependency>
      <groupId>org.apache.dubbo</groupId>
      <artifactId>dubbo</artifactId>
      <optional>true</optional>
  </dependency>
  ```
  optional=true：不传递给子模块，避免 common-web 本身不启动 Dubbo 却被强制带依赖。子模块（spring-cloud-system 等）自己已引 dubbo，编译无问题。

## 关键代码骨架

```java
// ===== MenuController.java（仅加 1 行注解）=====
@Operation(summary = "我的菜单树")
@GetMapping("/my")
@SaCheckLogin                    // ← 新增 L57
public R<List<MenuVO>> myMenus() {
    long loginId = StpUtil.getLoginIdAsLong();
    return R.ok(menuService.listMenusByUserId(loginId));
}
```

```java
// ===== GlobalExceptionHandler.java（5 个新增 + 删 1 个兜底）=====

// 新增 1：请求体 JSON 解析失败（400）
@ExceptionHandler(HttpMessageNotReadableException.class)
public ResponseEntity<R<Void>> handleMessageNotReadable(HttpMessageNotReadableException e,
                                                         HttpServletRequest req) {
    log.warn("[RequestBodyParse] {} {} -> cause={}", req.getMethod(), req.getRequestURI(),
            e.getMostSpecificCause().getMessage());
    String message = BizCode.PARAM_ERROR.getUserMessage() + "：请求体格式错误";
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(R.fail(BizCode.PARAM_ERROR, message));
}

// 新增 2：请求方法不支持（405）
@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
public ResponseEntity<R<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e,
                                                         HttpServletRequest req) {
    log.warn("[405 MethodNotAllowed] {} {} -> method={}", req.getMethod(), req.getRequestURI(),
            e.getMethod());
    String message = BizCode.METHOD_NOT_ALLOWED.getUserMessage() + "：" + e.getMethod();
    return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
        .body(R.fail(BizCode.METHOD_NOT_ALLOWED, message));
}

// 新增 3：资源不存在（404）
@ExceptionHandler(NoResourceFoundException.class)
public ResponseEntity<R<Void>> handleNoResource(NoResourceFoundException e, HttpServletRequest req) {
    log.warn("[404 NoResource] {} {} -> path={}", req.getMethod(), req.getRequestURI(),
            e.getResourcePath());
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(R.fail(BizCode.CONTENT_NOT_FOUND));
}

// 新增 4：DB 唯一约束冲突（409）
@ExceptionHandler(DuplicateKeyException.class)
public ResponseEntity<R<Void>> handleDuplicateKey(DuplicateKeyException e, HttpServletRequest req) {
    log.warn("[DB:DuplicateKey] {} {} -> cause={}", req.getMethod(), req.getRequestURI(),
            e.getMostSpecificCause().getMessage());
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(R.fail(BizCode.AUTH_USER_EXISTED));
}

// 新增 5：Dubbo RPC 调用失败（500 降级）
@ExceptionHandler(RpcException.class)
public ResponseEntity<R<Void>> handleRpc(RpcException e, HttpServletRequest req) {
    log.error("[DubboRpc] {} {} -> code={} msg={}", req.getMethod(), req.getRequestURI(),
            e.getCode(), e.getMessage());
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(R.fail(BizCode.RPC_ERROR));
}

// ==== 删除：@ExceptionHandler(Exception.class) 整段（L150-L155）====
```

## 三章两拍验收

- 章节 1：MenuController.java 仅含 1 行新增 `@SaCheckLogin`，不引入新字段。
- 章节 2：GlobalExceptionHandler.java 含 5 个新 catch（代码顺序与 D4 骨架一致），**无 `catch(Exception|Throwable)`**，共 12 个 @ExceptionHandler。
- 章节 3：`mvn -pl spring-cloud-common-web,spring-cloud-system -am compile -DskipTests` 通过。

两拍 curl（system 服务单独起，绕过网关直连 9002）：
1. C-P1-05 断言：`curl -s http://localhost:9002/api/menus/my | jq -e '.code == 21009'`（21009 = AUTH_TOKEN_MISSING，HTTP 401）→ 退出码 0。
2. C-P1-06 断言：`curl -s -X POST http://localhost:9002/api/menus/my | jq -e '.code == 10005'`（10005 = METHOD_NOT_ALLOWED，HTTP 405）→ 退出码 0。
