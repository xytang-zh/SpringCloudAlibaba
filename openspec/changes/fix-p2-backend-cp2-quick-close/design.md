# Change O1 Design: fix-p2-backend-cp2-quick-close

## Context

### 后端三条红线（强制）
1. 0 `@Autowired` → `@RequiredArgsConstructor` + final 注入
2. 0 `throw new RuntimeException` → `BizException(BizCode.XXX)`
3. 0 `catch(Exception|Throwable)` → 单 catch 最小异常类

### 现状证据（探查 file:line）

| 问题 | 文件 | 锚点 |
|---|---|---|
| C-P2-06 | `spring-cloud-blog/.../ArticleServiceImpl.java` | `:252-254`、`:311-313`、`:336-339` `mongoWriter() == null → BizException(CONTENT_NOT_FOUND)`；`:696-698` `mongoWriter()` getIfAvailable |
| C-P2-06 | `spring-cloud-common-core/.../BizCode.java` | `:65` `CONTENT_NOT_FOUND(30003, 404, "内容不存在")`；无 503 业务码（GW_DOWNSTREAM_UNAVAILABLE(50006,503) 在网关段） |
| C-P2-08 | `script/sql/mysql/03-nacos-config.sql` | `:69-80` spring-cloud-gateway.yaml 段，`:74` `/api/article/columns/**`、`:75` `/api/article/search`、`:77` `/api/system/public/**` |
| C-P2-08 | `spring-cloud-gateway/src/main/resources/application.yml` | `:121-135` 白名单已无 columns（M2 已清理） |
| C-P2-09 | `spring-cloud-system/.../EnumController.java` | `@RequestMapping("/enums")` + `list()` 返回 4 枚举，无鉴权 |
| C-P2-09 | `spring-cloud-blog/.../EnumController.java` | /enums 存在（ArticleStatus/CommentStatus/SyncStatus），网关未放行 |
| C-P2-10 | `spring-cloud-auth/.../controller/` | 无 EnumController；AuthController 9 端点（captcha/login/register/refresh/logout/me/password/kickout） |
| C-P2-11 | `spring-cloud-system/.../UserController.java` / `FileController.java` | UserController 无 uploadAvatar；FileController:34-39 POST /files/upload + @SaCheckLogin；FileServiceImpl:37 MAX_SIZE=5MB、:40 MIME 白名单、:45 MinioClient |
| C-P2-13 | `spring-cloud-blog/.../ArticleServiceImpl.java` | `:96-115` page（Caffeine 缓存 + selectPublishedPage）、`:132-165` detail；ArticleVO 仅 authorId |

### EnumMetaVO 结构（对齐 system 侧）
system EnumController 返回 `R<List<EnumMetaVO>>`，EnumMetaVO `{type, code, label}`。auth 新接口复用同一形状（auth 模块从 common-core 或自建 VO —— 需探查 EnumMetaVO 定义位置，若无跨模块共用则 auth 自建同形状 VO）。

## Goals
- **G1**：Mongo 未装配 → 503（新增 BizCode.SERVICE_UNAVAILABLE），3 处替换
- **G2**：Nacos 快照白名单与本地对齐（删 3 幽灵行）
- **G3**：枚举边界定义（system 注释 + blog /enums 网关放行）
- **G4**：auth 新增公开枚举接口
- **G5**：C-P2-11/13 核查闭环（证据入 checklist）

## Decisions

### D1: BizCode 新增 SERVICE_UNAVAILABLE(50007, 503)
- 值 `50007`（500xx 段递增，不与 GW_DOWNSTREAM_UNAVAILABLE 50006 冲突）
- 消息「服务暂不可用」+ log 模板「依赖组件不可用: {}」
- GlobalExceptionHandler 已处理 BizException 通用分支（按 BizCode.httpStatus 响应），无需改 handler

### D2: C-P2-06 只改「Mongo 未装配」分支，不 catch Mongo 运行时异常
- 探查显示 `mongoWriter()` 是 `getIfAvailable()` 判空——只改判空分支的 BizCode
- Mongo 运行时异常（连接超时等）：MongoLogWriter 内部 insert 异常会向上抛，但调用链 OperationLogAspect.asyncPersist 已 catch RuntimeException 仅 warn（异步不传播）；ArticleServiceImpl 的草稿保存路径（saveArticleDraft）若 Mongo 运行时异常会 500——**本 Change 不 catch**（红线 3：不 catch Exception；且 Mongo 高可用场景下运行时异常应暴露 500 而非吞掉），注释说明该边界

### D3: C-P2-08 只改 SQL 快照，并注明运维动作
- 删 3 行幽灵条目；提交后提示用户重放 `03-nacos-config.sql` 或手动在 Nacos 控制台删除（本地 yml 已正确，实际生效以 Nacos 配置中心为准）

### D4: C-P2-09 不拆组，走「边界注释 + 白名单对齐」
- system EnumController Javadoc 明确「公开元数据，无需登录」边界
- 网关白名单新增 `/api/blog/enums` 对齐系统行为
- 理由：system 无 private 枚举内容（角色/权限等级非枚举接口），拆组会产生空 private 组，属过度设计

### D5: C-P2-10 auth EnumController 一次返回 3 组
- `GET /api/auth/enums`（白名单 `/api/auth/**` 已通配放行）返回 `R<List<EnumMetaVO>>`，type 为 gender/userStatus/loginType，code 取枚举 name，label 取中文描述
- 复用 auth 已有枚举类：LoginTypeEnum、DeviceTypeEnum、UserStatus（探查确认存在）
- EnumMetaVO：查 common-core 是否已有该 VO（system 用啥就用啥）；若无共用则 auth 自建同形状（`com.xytang.auth.controller.vo.EnumMetaVO`）

### D6: C-P2-11/13 核查闭环
- 无代码改动；tasks.md T8 记录 grep 证据；checklist 勾选时「关联 Commit」填本 Change 主代码 commit（若本 Change 有代码提交）或注明「核查闭环，无代码改动」

## 三章两拍验收

### 三章（静态断言）
- 章 1：`grep -n "SERVICE_UNAVAILABLE" spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-core/src/main/java/com/xytang/common/core/response/BizCode.java` 命中 50007；`grep -rn "CONTENT_NOT_FOUND" spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/` 仅剩合理引用（如有）
- 章 2：`grep -n "columns\|/api/article/search\|/api/system/public" script/sql/mysql/03-nacos-config.sql` 0 命中；`grep -n "/api/blog/enums" spring-cloud-gateway/src/main/resources/application.yml` 命中
- 章 3：`ls spring-cloud-alibaba/spring-cloud-auth/src/main/java/com/xytang/auth/controller/` 含 EnumController.java；`grep -n "uploadAvatar" -r spring-cloud-alibaba/ --include="*.java"` 0 命中；`grep -n "getBriefByIds" spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/service/impl/ArticleServiceImpl.java` 0 命中（N+1 不存在证据）

### 两拍 curl
- 拍 1（503 语义）：停掉 Mongo（docker compose stop mongo）→ 登录后 POST 保存文章草稿 → 断言 `R.code == 50007`（原 30003），HTTP 503
- 拍 2（枚举公开）：游客 `GET /api/blog/enums` → 200（原 401）；游客 `GET /api/auth/enums` → 200；游客 `GET /api/system/enums` → 200（回归）

## 门禁
- `mvn -pl spring-cloud-services/spring-cloud-blog,spring-cloud-services/spring-cloud-system,spring-cloud-auth,spring-cloud-gateway,spring-cloud-common/spring-cloud-common-core -am compile -DskipTests checkstyle:check -q`
- 红线自检：新增代码 0 @Autowired / 0 RuntimeException / 0 catch Exception