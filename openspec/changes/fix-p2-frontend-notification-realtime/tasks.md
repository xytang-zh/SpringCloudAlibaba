# Change P2 Tasks: fix-p2-frontend-notification-realtime

## 10 步断点恢复流程

- [x] T1 读 spec.md 对应章节（B-P2-11/B-P2-14 索引）+ 读 issues-checklist.md 目标行状态
- [x] T2 建 openspec/changes/fix-p2-frontend-notification-realtime 四件套骨架
- [x] T3 openspec validate fix-p2-frontend-notification-realtime --type change 必须 Validated
- [x] T4 探查：NavBar/Messages 未读数 / NotificationController / Monitor WS query token 先例 / DOMPurify 已实现（design.md Context）
- [x] T5 写代码：
  - [x] T5.1 【后端】新建 NotificationSseRegistry（ConcurrentHashMap 注册表 + 心跳 + 清理）
  - [x] T5.2 【后端】NotificationController 新增 GET /notifications/stream（@SaCheckLogin + SseEmitter 1h + 心跳 30s）
  - [x] T5.3 【后端】通知创建方推送 unread-count 事件（复用 countUnread 查询）
  - [x] T5.4 【网关】blog 路由加 metadata.response-timeout 3600000（SSE 超时排除）
  - [x] T5.5 【前端】NavBar EventSource 订阅（?token= query 方案 + 未读数更新 + 指数退避重连上限 8 次 + 卸载清理）
  - [x] T5.6 【B-P2-14】核查证据收集（DOMPurify sanitize 白名单 + renderHighlight 转义链）——无代码改动
- [x] T6 红线自检：后端 0 @Autowired / 0 RuntimeException / 0 catch Exception；前端 0 any / 0 裸 catch
- [x] T7 质量门禁：后端 `mvn -pl spring-cloud-services/spring-cloud-blog -am compile -DskipTests checkstyle:check -q` + 前端 `pnpm typecheck` + `pnpm build`
- [x] T8 验收：三章静态断言（grep 3 项）+ 两拍（curl -N SSE 收事件 / 前端红点实时变化）
- [x] T9 Git 双提交：主代码 commit b64c33e → checklist 2 行回写 ✅（B-P2-14 注明核查闭环）→ docs commit d8a528f
- [x] T10 输出交付报告：commit pair (b64c33e, d8a528f) / 6 文件（2 新建）/ SSE 实测事件示例（unread-count data:2）/ 失败项 []

## 跨 Agent 断点恢复

1. openspec status 看 tasks 未勾项（从最小 T 序号继续）
2. **前置依赖：O1/O2/N1/N2 必须先提交**（gateway yml 与 NavBar.vue 冲突），确认 git log 有第一波提交后再动
3. T5.5 的 baseUrl 与 Monitor.vue 同源（执行时对齐环境变量）
4. SSE 验收需 blog 服务 + 网关 + Redis 运行，环境不可用则记录「待验」不阻塞提交