## 1. 核心代码修改（SaAuthWebFilter 放行 OPTIONS）

- [x] 1.1 在 `spring-cloud-alibaba/spring-cloud-gateway/src/main/java/com/xytang/gateway/filter/SaAuthWebFilter.java` 的 `filter()` 方法最前面新增 `HttpMethod.OPTIONS` 判断：命中则直接 `return chain.filter(exchange)`，并补充符合项目注释规范的三段式行尾注释（说明"预检请求不携带 Authorization 头、无业务语义，交 CORS 过滤器处理响应头"）。验收：`mvn checkstyle:check -pl spring-cloud-gateway` 通过。
- [x] 1.2 确认修改不改变非 OPTIONS 请求的既有鉴权行为（白名单放行、Token 校验、401 响应、`X-Login-Id` 透传逻辑均不动）。验收：代码 diff 仅增加 OPTIONS 分支，无其他逻辑改动。

## 2. 测试覆盖（WebTestClient）

- [x] 2.1 确认网关测试需要的依赖（`spring-boot-starter-test` / `spring-cloud-starter-gateway` 自带 `WebTestClient`）已在 `spring-cloud-gateway/pom.xml` 中具备；若缺失，按父 POM 版本约束补充测试依赖。验收：`mvn dependency:tree -pl spring-cloud-gateway` 无测试依赖缺失告警。
- [x] 2.2 新建测试类 `spring-cloud-alibaba/spring-cloud-gateway/src/test/java/com/xytang/gateway/filter/SaAuthWebFilterOptionsTest.java`（若 `src/test` 目录结构缺失则一并创建），用 `WebTestClient` 构造 `OPTIONS` 请求（携带 `Origin` 与 `Access-Control-Request-Method` 头）访问非白名单路径（如 `/api/system/users`），断言返回 HTTP 200 且响应含 CORS 相关头（`Access-Control-Allow-Origin`）。验收：测试通过。
- [x] 2.3 在测试中补充对照用例：不带 Token 的 `GET` 请求访问同一非白名单路径仍返回 401（证明放行仅针对 OPTIONS，真实请求鉴权未弱化）。验收：测试通过。
- [x] 2.4 运行 `mvn test -pl spring-cloud-gateway -am`，确认新增测试通过且既有测试无回归。验收：BUILD SUCCESS。

## 3. 手工验证与收尾

- [x] 3.1 启动网关（`java -jar` 或 IDEA 运行，依赖 Nacos 配置齐全），用 curl 模拟跨域预检：`curl -i -X OPTIONS http://localhost:8080/api/system/users -H "Origin: http://localhost:5173" -H "Access-Control-Request-Method: GET"`，确认返回 200 且含 CORS 头、非 401。验收：curl 输出符合预期。
- [x] 3.2 验证受保护接口真实请求仍需要 Token：`curl -i http://localhost:8080/api/system/users`（无 Token）返回 401 结构化响应。验收：与修改前行为一致。
- [x] 3.3 更新 `spring-cloud-alibaba/CLAUDE.md` 或网关子模块 CLAUDE.md 中"网关鉴权"部分，补充"OPTIONS 预检直接放行"的行为说明（若该文档描述鉴权流程则必须同步，避免文档与实现脱节）。验收：文档已同步。