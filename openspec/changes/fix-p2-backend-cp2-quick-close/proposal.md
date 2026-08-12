# Change O1 Proposal: fix-p2-backend-cp2-quick-close

## 1. Why

本 Change 打包 6 条后端 P2 链路问题（C-P2-06/08/09/10/11/13）。**探查发现其中 3 条（08/11/13）主体已随 M2/L2 修复，本 Change 做残留清理 + 核查闭环；另 3 条（06/09/10）为真实代码改动。**

| ID | 现状（探查证据） | 影响 |
|---|---|---|
| C-P2-06 | `ArticleServiceImpl.java:252-254/311-313/336-339`：`mongoWriter() == null` 时 `throw new BizException(BizCode.CONTENT_NOT_FOUND)` —— Mongo 未装配时误报「内容不存在 404」 | 运维收到 404 误导，「内容不存在」语义错误，实际是存储降级不可用 |
| C-P2-08 | 本地 `gateway application.yml` 白名单已无 `/columns`（M2 已删）；但 **Nacos 配置快照 `script/sql/mysql/03-nacos-config.sql:74-77` 仍含** `/api/article/columns/**`、`/api/article/search`、`/api/system/public/**`（旧幽灵条目） | Nacos 配置「可覆盖补充」白名单，若 Nacos 侧配置生效会放行不存在路由（404 透传）或旧路径误放行 |
| C-P2-09 | `EnumController.java`（system）无鉴权，返回 UserStatus/CommonStatus/MenuVisible/AlertStatus 4 枚举；白名单 `/api/system/enums/**` 已放行；blog 侧也有 `/enums`（ArticleStatus/CommentStatus/SyncStatus）但**网关未放行** `/api/blog/enums` | 公开/私有边界未定义：游客可读的枚举集与登录态可见的枚举集无明确划分；blog 枚举游客访问 401 不一致 |
| C-P2-10 | auth 服务**无 EnumController**（glob 0 命中）；前端 Login.vue 已无写死「男/女」（grep 0 命中，已有 `@sca/api` enum.ts 走 system/blog 接口） | auth 域枚举（gender/userStatus/loginType）无服务端元数据出口，前端登录相关枚举依赖 system 服务，跨服务边界不清 |
| C-P2-11 | **UserController 已无 uploadAvatar**（grep 0 命中）；头像经 `UserUpdateDTO.avatar` 字符串更新（UserServiceImpl:164-166）；FileController.upload（MinIO + 5MB + MIME 白名单）为唯一上传入口；前端 L2 已统一 `POST /api/system/files/upload` | 职责重叠历史问题已解决，需核查闭环（无残留双实现） |
| C-P2-13 | `ArticleVO` 仅含 `authorId`（String），`ArticleServiceImpl.page/detail` **无逐条 selectById / 无 getBriefByIds 调用**；blog 内唯一 for selectById 是 CommentServiceImpl:253-256（删除级联统计，非作者填充） | 详情页/列表页作者信息 N+1 **不存在**（C-P1-01 修复后此处无同类问题），核查闭环 |

## 2. What Changes

### 2.1 C-P2-06 Mongo 降级语义修正（真实代码改动）
**文件：`spring-cloud-common/spring-cloud-common-core/src/main/java/com/xytang/common/core/response/BizCode.java`**
- 新增常量 `SERVICE_UNAVAILABLE(50007, 503, "服务暂不可用", ...)`（503 段，与 GW_DOWNSTREAM_UNAVAILABLE 50006 并列但语义为「依赖组件不可用」）

**文件：`spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/service/impl/ArticleServiceImpl.java`**
- 3 处 `throw new BizException(BizCode.CONTENT_NOT_FOUND)` → `throw new BizException(BizCode.SERVICE_UNAVAILABLE, "日志存储暂不可用")`（Mongo 未装配 = 依赖组件不可用，503 语义正确，不误导为内容 404）

### 2.2 C-P2-08 Nacos 白名单残留清理
**文件：`script/sql/mysql/03-nacos-config.sql`（spring-cloud-gateway.yaml 段 L69-80）**
- 删除 3 行幽灵/旧条目：`- /api/article/columns/**`、`- /api/article/search`、`- /api/system/public/**`
- 保留现有正确条目（与本地 application.yml:121-135 对齐：/api/auth/**、/api/article/articles/**、/api/comments/search、/api/system/enums/** 等）
- **注意**：SQL 是 Nacos 配置快照，改动后需在 Nacos 控制台同步更新（或重放 SQL），design.md 注明运维动作

### 2.3 C-P2-09 枚举边界定义
**文件：`spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/controller/EnumController.java`**
- 保持公开（4 枚举均为公开元数据，无鉴权正确），类 Javadoc 补「公开边界」说明
- **文件：`spring-cloud-gateway/src/main/resources/application.yml`**
- 白名单新增 `/api/blog/enums`（对齐 system 侧公开行为，blog 枚举游客可读）

### 2.4 C-P2-10 auth 枚举接口
**文件：`spring-cloud-auth/src/main/java/com/xytang/auth/controller/EnumController.java`（新建）**
- `@RequestMapping("/enums")` + `@GetMapping("/public/genders")`、`/public/user-statuses`、`/public/login-types`（或合并 `list()` 返回 gender/userStatus/loginType 三组）
- 复用 system 侧 `EnumMetaVO` 结构（common-dubbo 或各自定义——对齐 system 的 `{type, code, label}` 形状）
- 前端不强制切换（登录页已无写死枚举），接口作为 auth 域元数据出口，供未来消费

### 2.5 C-P2-11 核查闭环（无代码改动）
- 证据收集：UserController 无 uploadAvatar、FileController 唯一上传入口、前端 uploadImage 已统一路径 → checklist 勾选 + 备注「核查无重叠」

### 2.6 C-P2-13 核查闭环（无代码改动）
- 证据收集：ArticleVO 仅 authorId、page/detail 无逐条作者查询、blog 无 for selectById 填充作者 → checklist 勾选 + 备注「核查无 N+1」

## 3. Capabilities

- Mongo 未装配时文章保存/草稿接口返回 503 而非 404（运维语义正确）
- Nacos 与本地白名单一致，无幽灵 columns 放行
- 枚举公开/私有边界文档化，blog 枚举游客可读
- auth 服务具备域内枚举元数据出口

## 4. Impact / 兼容性

- BizCode 新增常量不影响既有编号（50007 递增）
- Nacos 快照改动需重放 SQL 才生效（本地开发环境 Nacos 启动时若配置中心有旧内容，以 Nacos 实际配置为准）
- 白名单新增 `/api/blog/enums` 扩大公开范围，无破坏性
- auth EnumController 为新增端点，前端暂不消费，无兼容问题

## 5. Non-Goals

1. ❌ 不创建 ColumnsController（C-P2-08 只清白名单，接口缺失属产品决策另议）
2. ❌ 不拆 system 枚举为 public/private 两组（4 枚举均公开元数据，拆分无实际 private 内容）
3. ❌ 不改前端登录页枚举来源（已无写死，切换成本 > 收益）
4. ❌ 不新增 RedisOperator zset 等（C-P2-12 属 O2）
5. ❌ 不补网关限流（C-P2-05 属 O2）