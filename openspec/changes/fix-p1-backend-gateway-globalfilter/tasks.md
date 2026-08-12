# Change Tasks: fix-p1-backend-gateway-globalfilter

## 待办事项

- [x] T1: 创建 Change G 四件套骨架：.openspec.yaml + proposal/design/tasks
- [x] T2: Proposal.md 5 章（Why/What Changes/Capabilities/Impact/Non-Goals）完成
- [x] T3: Design.md Context 3 条 + Goals/Non-Goals + D1~D5 决策 + 三章两拍验收脚本
- [x] T4: **扫描验证 openspec 四件套字段齐全**（与参考 Change F 对齐）
- [x] T5: 新建 `PathSanitizerGlobalFilter`（顺序 HIGHEST_PRECEDENCE + 5）：normalize 路径 + 透传 X-Gateway-Path + mutate request（若路径变化）
- [x] T6: 新建 `TraceIdGlobalFilter`（顺序 HIGHEST_PRECEDENCE + 10）：读/生成 X-Trace-Id → exchange attribute + request header + response header + MDC + doFinally 清理
- [x] T7: 新建 `RequestLogGlobalFilter`（顺序 HIGHEST_PRECEDENCE + 100）：记录 method/path/traceId/status/durationMs/bytes，2xx INFO，4xx/5xx WARN
- [x] T8: 给旧 `TraceIdGatewayFilterFactory` 加 `@Deprecated` + 注释，指向 `TraceIdGlobalFilter`
- [x] T9: 给旧 `LogGatewayFilterFactory` 加 `@Deprecated` + 注释，指向 `RequestLogGlobalFilter`
- [x] T10: 给旧 `PathGatewayFilterFactory` 加 `@Deprecated` + 注释，指向 `PathSanitizerGlobalFilter`
- [x] T11: 清理 `application.yml`：删除所有路由下的 `name: TraceId / Path / Log` 行，保留 StripPrefix=2
- [x] T12: 质量门禁：`mvn -pl spring-cloud-gateway -am compile -DskipTests checkstyle:check -q` 成功
- [x] T13: 检查 test 目录下 SaAuthWebFilterOptionsTest：无 @MockBean 引入（如无 GlobalFilter WebFluxTest 则跳过）
- [x] T14: Git 主代码提交首行：`feat(gateway): [C-P1-02] TraceId/Path/Log 三过滤器升级为 GlobalFilter+Ordered 全局覆盖`（fab0be6）
- [x] T15: 更新 issues-checklist.md C-P1-02 行：✅ 已修复待验 + 实际工时 ~0.5d + Trae + 真实 commit hash + fix-p1-backend-gateway-globalfilter
- [x] T16: Git docs 回写提交（checklist 变更单独 commit，hash: d39562c）
- [x] T17: 核对最终交付物：commit hash pair (fab0be6, d39562c) / 3 GlobalFilter Ordered 值 (5/10/100) / Local→Global 迁移清单 / 失败项：无

## 跨 AI 断点恢复 10 步（5 分钟工作流）

1. `git status` → 查看未提交文件（gateway filter/*.java 与 application.yml）；
2. `git log -1` → HEAD 是否为 WIP；
3. 打开 issues-checklist.md C-P1-02 行确认状态；
4. 读本 tasks.md 未勾选项从第一个 Tn 继续；
5. 若 T5-T7 未开始，先写 PathSanitizerGlobalFilter（最早执行），再 TraceIdGlobalFilter，最后 RequestLogGlobalFilter；
6. 每写 1 个 GlobalFilter 执行 T12 compile 验证，避免积累错误；
7. T8-T10 @Deprecated 注释不影响编译，可放在代码改造完后批量加；
8. T11 清理 YAML 后，再次启动网关验证 404 路由也有 X-Trace-Id 头；
9. 最后回写 C-P1-02 真实 commit hash 与实际工时；
10. Git 双提交（主代码单独 commit，checklist 单独 commit）。
