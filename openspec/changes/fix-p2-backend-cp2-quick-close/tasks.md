# Change O1 Tasks: fix-p2-backend-cp2-quick-close

## 10 步断点恢复流程

- [x] T1 读 spec.md 对应章节（C-P2-06~11 索引）+ 读 issues-checklist.md 目标行状态（6 行 ⏳ + C-P2-13 备注）
- [x] T2 建 openspec/changes/fix-p2-backend-cp2-quick-close 四件套骨架
- [x] T3 openspec validate fix-p2-backend-cp2-quick-close --type change 必须 Validated
- [x] T4 探查：Mongo 未装配 3 处 / Nacos 快照幽灵 3 行 / system+blog EnumController / auth 无枚举 / uploadAvatar 已无 / ArticleVO 无 N+1（design.md Context）
- [x] T5 写代码：
  - [x] T5.1 【C-P2-06】BizCode 新增 `SERVICE_UNAVAILABLE(50007, 503, "服务暂不可用")`
  - [x] T5.2 【C-P2-06】ArticleServiceImpl 3 处 CONTENT_NOT_FOUND → SERVICE_UNAVAILABLE（「日志存储暂不可用」）
  - [x] T5.3 【C-P2-08】03-nacos-config.sql 删除 3 行幽灵白名单（columns/search/public）
  - [x] T5.4 【C-P2-09】system EnumController Javadoc 补公开边界说明
  - [x] T5.5 【C-P2-09】gateway application.yml 白名单新增 `/api/blog/enums`
  - [x] T5.6 【C-P2-10】auth 新建 EnumController（gender/userStatus/loginType 三组，EnumMetaVO 形状对齐 system）
  - [x] T5.7 【C-P2-11】核查证据收集（grep uploadAvatar 0 命中）——无代码改动
  - [x] T5.8 【C-P2-13】核查证据收集（ArticleServiceImpl 无 getBriefByIds/无 for selectById 作者查询）——无代码改动
- [x] T6 红线自检：grep `@Autowired` / `throw new RuntimeException` / `catch (Exception` 新增代码全 0；BizCode 编号无冲突
- [x] T7 质量门禁：`mvn -pl spring-cloud-services/spring-cloud-blog,spring-cloud-services/spring-cloud-system,spring-cloud-auth,spring-cloud-gateway,spring-cloud-common/spring-cloud-common-core -am compile -DskipTests checkstyle:check -q` → 0 violation
- [x] T8 验收：三章静态断言（grep 5 项）+ 两拍 curl（Mongo 停 → 503；枚举 3 端点游客 200）
- [x] T9 Git 双提交：主代码 commit 26eb464 → checklist 6 行回写 ✅（C-P2-11/13 注明核查闭环）→ docs commit 82552c7
- [x] T10 输出交付报告：commit pair (26eb464, 82552c7) / 9 文件（2 新建）/ curl 待验 / 失败项 []

## 跨 Agent 断点恢复

1. openspec status 看 tasks 未勾项（从最小 T 序号继续）
2. 代码未完成 → T5.x 对应子项；已完成 → T9 双提交
3. 注意：C-P2-11/13 是核查项，无代码，别误改文件
4. Nacos 快照改动提交后需提醒用户重放 SQL（或 Nacos 控制台同步）