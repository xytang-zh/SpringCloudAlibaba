# SCA 全栈 Lab · 项目交接文档（Claude Code 接手）

> 生效日期：2026-08-12 ｜ 编写人：Trae AI ｜ 工作目录：`d:\WorkSpace\Projects\sca-fullstack-lab`
> **一句话接手原则**：每个 Issue = 一个 OpenSpec Change 目录（四件套）+ Git **双提交**（主代码 → checklist 回写）+ 严格遵守**后端三条红线** + **前端 TS strict** + **质量门禁 0 violations**。
> **当前关闭率**：✅ 66 / 66 = **100%**（2026-08-12 Claude Code 按 N→O→P 三阶段全部闭环，含新增 C-P2-12/13 核查行）
> **实施记录**：N1/N2/O1/O2/P1/P2 六个 Change 全部双提交（见附录 1 下半部分），其中 5 条按探查改为核查闭环（C-P2-11/12/13、B-P2-14、A-P2-04），避免无效代码。

---

## 目录

1. [项目概览与技术栈（Monorepo 双栈）](#1-项目概览与技术栈monorepo-双栈)
2. [14 里程碑进度看板（D1~D14）](#2-14-里程碑进度看板d1d14)
3. [已完成 38 条问题全景（Change A~M · 含真实 commit hash）](#3-已完成-38-条问题全景change-am--含真实-commit-hash)
4. [未完成 26 条问题逐项 + 推荐 Change N/O/P 拆分路线图](#4-未完成-26-条问题逐项--推荐-change-nop-拆分路线图)
5. [核心开发规范（⭐ 重中之重 · 不遵循会被 Checkstyle/TSC 阻断）](#5-核心开发规范-重中之重--不遵循会被-checkstyle-tsc-阻断)
6. [质量门禁标准命令（⭐⭐⭐ · 每条必跑）](#6-质量门禁标准命令--每条必跑)
7. [Windows PowerShell 5 环境注意事项（⭐ 必看 · 避免 80% 低级错误）](#7-windows-powershell-5-环境注意事项-必看--避免-80-低级错误)
8. [AI 断点恢复机制（每个 Change 自带四件套）](#8-ai-断点恢复机制每个-change-自带四件套)
9. [关键代码锚点索引（快速定位 · 节省 30% grep 时间）](#9-关键代码锚点索引快速定位--节省-30-grep-时间)
10. [下一阶段推荐执行顺序（Claude Code 按此顺序走 = 最快通关）](#10-下一阶段推荐执行顺序claude-code-按此顺序走--最快通关)
11. [附录 1：所有已完成 Change 四件套目录 + commit hash 映射表](#11-附录-1所有已完成-change-四件套目录--commit-hash-映射表)

---

## 1. 项目概览与技术栈（Monorepo 双栈）

### 1.1 目录结构

```
sca-fullstack-lab/                      ← 工作根目录（本文档位置）
├── HANDOVER_TO_CLAUDE.md               ← 本文档
├── openspec/                           ← OpenSpec 规范驱动中枢
│   ├── specs/
│   │   └── project-audit-issues/       ← 主 Spec：64 项审计问题 + 里程碑 + 交叉依赖矩阵
│   │       ├── spec.md                 ← ⭐ MUST READ：每个问题原文 + Go/No-Go 约束（如 A-P0-03→A-P1-03 顺序）
│   │       └── issues-checklist.md     ← ⭐ MUST READ：每行状态/commit/工时/Change 名（改状态只改这个文件）
│   ├── changes/                        ← 每个 Change = 1 个独立子目录（四件套）
│   │   ├── fix-p0-security-permissions/   (Change A)
│   │   ├── fix-p0-cache-dubbo/            (Change B/C 合)
│   │   ├── fix-p1-backend-refresh-token/  (Change D)
│   │   ├── fix-p0-frontend-token-refresh/ (Change E)
│   │   ├── fix-p1-backend-redis-operator/ (Change F)
│   │   ├── fix-p0-auth-decouple-system/   (Change G)
│   │   ├── fix-p1-backend-d67-baseline/   (Change H)
│   │   ├── fix-p0-frontend-tokenize/      (Change I)
│   │   ├── fix-p1-backend-follow-nplusone/  ... gateway-globalfilter/  ... messages-auth/  (Change J 三条)
│   │   ├── fix-p1-frontend-k1-login-author/ ...k2-write-author-reload/ ...k3-social/  (Change K 三条)
│   │   ├── fix-p2-frontend-auth-consistency/ ...author-ux-swallow/  (Change L 两条)
│   │   ├── fix-p2-backend-dubbo-uniform-version/ ...gateway-onlineuser/  (Change M 两条)
│   │   └── (未来 Change N~P 请按命名规则继续新增)
│   └── (openspec 配置文件)
├── spring-cloud-alibaba/             ← 后端 Maven Monorepo（Java 17 · Spring Cloud Alibaba 2022）
│   ├── pom.xml                       ← 根父 POM：4 个一级子模块 = common/services/auth/gateway
│   ├── spring-cloud-common/
│   │   ├── spring-cloud-common-core/     ← 红线 1 允许的纯 util/DTO（RedisOperator 曾误放此处导致缺类，已迁移到 common-redis）
│   │   ├── spring-cloud-common-dubbo/    ← Dubbo 接口契约（UserRpcService / SocialRpcService 等，Consumer/Provider 共同依赖）
│   │   ├── spring-cloud-common-redis/    ← ⭐ 所有 Redis 相关：RedisConfig + **RedisOperator（Change F 交付，单 catch NonTransientDataAccessException）**
│   │   ├── spring-cloud-common-sa-token/ ← Sa-Token 组件（StpInterfaceImpl 走 Dubbo，XLoginIdTrustDao 读 X-Login-Id）
│   │   ├── spring-cloud-common-web/      ← 全局异常 GlobalExceptionHandler（Change H 补 6 类异常）+ web 配置
│   │   └── spring-cloud-common-xxl-job/
│   ├── spring-cloud-services/
│   │   ├── spring-cloud-blog/        ← 文章/评论/通知/关注/点赞（Mapper + Service + Controller + Job）
│   │   ├── spring-cloud-system/      ← 用户/角色/权限/菜单/枚举/统计/上传
│   │   └── spring-cloud-monitor/     ← 监控 WS 端点
│   ├── spring-cloud-auth/            ← 认证服务：Login/Register/Refresh/Kickout（**Change G 已删除跨库 JOIN，绝对不允许再引入 system mapper**）
│   └── spring-cloud-gateway/         ← 网关：SaAuthWebFilter + 3 GlobalFilter（Trace/Path/Log · Change H/J2 交付）
└── vue-web-ui/                       ← 前端 pnpm Monorepo（Vue 3 + TS strict + Vite + Naive UI + UnoCSS）
    ├── packages/
    │   ├── api/        ← @sca/api：request.ts（⭐ Change E 交付 401 合并刷新队列 + failPending 回跳登录）
    │   ├── types/      ← @sca/types：全局 VO/DTO interface（ArticleVO/UserVO 等）
    │   ├── uno-preset/ ← ⭐ 设计 Token 中枢（Change I 交付 11 枚功能色 + CSS var 注入 preflight）
    │   ├── composables/ ← useWebSocket（⭐ 指数退避重连 1s→2s→4s→8s 封顶）+ useInfiniteScroll
    │   └── ui/         ← 通用 UI 组件（Shortcut/Avatar/TocNav...）
    └── src/
        ├── router/index.ts         ← ⭐ beforeEach 登录拦截（Change J3 补 /messages 鉴权 + startsWith 双保险）
        ├── stores/user.ts          ← ⭐ 登录态（Change L1 交付 Pinia<->localStorage 双写 + 跨 Tab storage 事件）
        └── views/
            ├── Login.vue           ← B-P1-01 已交付 Naive UI FormRules（6 条校验，替代手动 if）
            ├── Write.vue           ← B-P1-03 已交付 isDirty + 路由/浏览器 离开确认双通道
            ├── AuthorProfile.vue   ← B-P1-08 已交付 watch params.id + requestId 竞态版本号
            ├── ArticleDetail.vue   ← B-P1-02/L1/L2 已补作者卡片/评论数同步/点赞 CAS
            └── Monitor.vue         ← B-P1-07 已交付 WS Query token（含空格 Bearer encodeURIComponent）
```

### 1.2 关键技术栈速查

| 层 | 选型 | 版本（如已知） | 红线/约束 |
|---|---|---|---|
| **后端语言** | Java | 17（LTS） | 禁止新增 `@Autowired`（用 `@RequiredArgsConstructor final` 注入） |
| **后端框架** | Spring Boot 3 + Spring Cloud Alibaba 2022.x | - | 禁止 `throw new RuntimeException`（统一 BizCode 自定义异常） |
| **缓存** | Spring Data Redis + Lettuce | - | **禁止裸 `stringRedisTemplate.xxx()` 无 try/catch**；统一用 RedisOperator（NonTransientDataAccessException 单 catch） |
| **RPC** | Apache Dubbo 3.x + Nacos 注册中心 | - | **@DubboService/Reference 必须带 `version=DubboConstant.V1` + check=false + timeout=3000**（Change M1 交付 DubboConstant，避免 magic string） |
| **ORM** | MyBatis-Plus + HikariCP + Dynamic DS | - | N+1 禁止；IN 批量 + GROUP BY 聚合（参考 Change J1 C-P1-01） |
| **鉴权** | Sa-Token 1.3x + 自定义 SaAuthWebFilter | - | 禁止直接信 `X-Login-Id`；任何需登录接口加 `@SaCheckLogin`；先 `isIgnorePath()` 再 check（见 C-P2-02 修复） |
| **网关** | Spring Cloud Gateway（Reactor/WebFlux） | - | Filter 必须 `GlobalFilter + Ordered`（不能用局部 GatewayFilterFactory，参考 Change J2） |
| **前端框架** | Vue 3（Composition API + `<script setup lang="ts">`）+ Vite 5x | - | TS strict，禁止 `: any` |
| **UI 组件库** | Naive UI + UnoCSS（原子化） | - | **禁止 hex/rgba 硬编码**；统一用 UnoCSS text-brand/bg-like 语义通道或 var(--color-xxx)（Change I 交付功能色） |
| **前端包管理器** | pnpm（workspace 协议） | ≥ 8 | 禁止 `npm install`，**必须 `pnpm install --frozen-lockfile`** |
| **状态管理** | Pinia（`stores/*.ts`） | - | 登录态必须双写 Pinia + localStorage + 监听跨 Tab storage 事件（Change L1 已实现） |
| **HTTP/WS** | Axios（`@sca/api/request.ts`） + 原生 WebSocket | - | 401 走刷新队列（禁止重复刷新）；WS 失败必须指数退避（useWebSocket 已交付）；catch 必须带命名变量（禁止裸 `catch {}`） |
| **文档驱动** | OpenSpec（`openspec` CLI） | - | 每个 Change = 四件套 `.openspec.yaml/proposal/design/tasks`；先 `openspec validate --changes <change-dir-name>` 再写代码 |

---

## 2. 14 里程碑进度看板（D1~D14）

| ID | 里程碑名称 | 天 | 交付内容 | 计划工时 | 状态 |
|---|---|---:|---|---:|---|
| **D1** | 🔴 安全紧急日 | 第 1 天 | P0 13 项 + A-P0-03 | 2.5d | **✅ 100%** |
| **D2-3** | 🏗️ 架构解耦 | 第 2-3 天 | C-P0-01 Auth 去 System 直连 + A-P0-01 布局 | 2.5d | **✅ 100%**（G 已关 C-P0-01；A-P0-01/02 Change A 已完成） |
| **D4-5** | 🪪 Token 与缓存降级 | 第 4-5 天 | C-P1-03 Refresh + B-P0-03 前端队列 + C-P1-04 RedisOperator + B-P0-05 | 2d | **✅ 100%**（D/E/F 交付） |
| **D6-7** | ⚡ 性能与网关基线 | 第 6-7 天 | C-P1-01 N+1 / C-P1-05 Menu / C-P1-06 Exception + C-P1-02 Gateway GF | 2.5d | **✅ 100%**（H1 + H2/J1 + J2） |
| **D8-10** | 🧩 前端功能 B-P1 | 第 8-10 天 | B-P1-01~08 共 8 项 | 2d | **✅ 100%**（J3 + K1/K2/K3 交付） |
| **D11-14** | 🧹 长尾与回归 | 第 11-14 天 | A-P0-03/A-P1~2/B-P2/C-P2 36 项 + 全回归 | 3d | **🔄 约 39%**（I + L1/L2 + M1/M2 已关 14 条，**剩 22 条未关 + 4 条扩展 → 26 条未修**） |

---

## 3. 已完成 38 条问题全景（Change A~M · 含真实 commit hash）

> 注：每个 Change 的「主代码 commit」→「docs(checklist) commit」严格分离，一一对应。回写的 **真实 hash** 已填到 `issues-checklist.md` 对应行第 9 列。

### 3.1 按 Change 索引（Claude 查阅每个 Change 的 design.md 决策就不会走弯路）

| # | Change 代号 | 目录名（`openspec/changes/xxx`） | 主代码 commit | checklist 回写 commit | 关闭 Issue | 核心交付（一句话） |
|---|---|---|---|---|---|---|
| A | `A` | `fix-p0-security-permissions` | 5d95f08 | (与 B 合并) | A-P0-01/02 + B-P0-04 + C-P0-04 + C-P1-03 前置缓存驱逐 | 前端 P0 顶栏/卡片双边框 + 后端管理接口 5 个越权洞 + PermissionCacheEvictor（NonTransientDataAccessException 模板，Change F 复用） |
| B/C | `B/C` | `fix-p0-cache-dubbo` | ... | ... | C-P0-02（缓存一致性）+ C-P0-03（Dubbo 4 处无兜底） | 缓存失效 + Dubbo catch RpcException 空列表/降级模板（所有后续 Dubbo 都抄这个） |
| D | `D` | `fix-p1-backend-refresh-token` | ae4c9b6 | (前置) | C-P1-03 | `/auth/refresh` 端点生成/校验 RefreshToken；Dubbo 兜底模板验证（父类/子类 multi-catch 并列编译错 → 改单 catch） |
| E | `E` | `fix-p0-frontend-token-refresh` | 3bbfc6a | 5a9e0f4 | B-P0-03 | `request.ts` 401 合并刷新队列（pendingReq 锁 + failPending + redirect 登录一条龙） |
| F | `F` | `fix-p1-backend-redis-operator` | 12f4ae0 | c1b7ea1 | **C-P1-04（🔴 雪崩级）** | `RedisOperator` 统一封装：所有方法单 catch `NonTransientDataAccessException`（覆盖连接/序列化/超时/系统异常）；StpInterface/Notification/Article/Comment/两Job/User 6 模块迁移 |
| G | `G` | `fix-p0-auth-decouple-system` | 0e5af88 | d8bc4d3 | **C-P0-01（🔴 P0 最后一个）** | Auth 去 System 库跨库 JOIN：两条 SQL 迁到 UserRpcService；@DubboReference 四件套 + retries=0；UserRpcServiceImpl 加 version=1.0.0 |
| H | `H` | `fix-p1-backend-d67-baseline` | 930feb6 | f1dd899 | C-P1-05 + C-P1-06 | Menu.myMenus 加 @SaCheckLogin 防 X-Login-Id 伪造；GlobalExceptionHandler 补 6 类异常（404/405/409/RPC/JSON 解析）+ 删 catch(Exception.class) |
| I | `I` | `fix-p0-frontend-tokenize` | 25c2e7f | f6448e5 | A-P1-03 + **A-P0-03** | ⭐ 先补 Token：11 枚语义色（text-like/bg-danger-deep/...）+ UnoCSS 原子类 + CSS var；再批量替换 117→87 处硬编码；16 处保留（hljs/SVG）符合 spec L52 约束 |
| J1 | `J1` | `fix-p1-backend-follow-nplusone` | 5b24027 | b1797b5 | C-P1-01 | Follow 分页 22→4 SQL：逐用户 COUNT(×20) → GROUP BY IN(×2) |
| J2 | `J2` | `fix-p1-backend-gateway-globalfilter` | fab0be6 | d39562c | C-P1-02 | 3 过滤器升级 GlobalFilter+Ordered：PathSanitizer(-2147483643) → TraceId(-2147483638) → RequestLog(-2147483548)；删 16 处路由级重复绑定；monitor-ws 原漏绑自动覆盖 |
| J3 | `J3` | `fix-p1-frontend-messages-auth` | 63dbb94 | fb543ae | B-P1-06 | /messages 路由 meta.requiresAuth=true + beforeEach `startsWith('/messages')` 双保险 |
| K1 | `K1` | `fix-p1-frontend-k1-login-author` | dfa473f | (回写合并到 K) | B-P1-01 + B-P1-02 | Login 6 条 FormRules（账号/密码/验证码）替代手动 if；ArticleDetail 作者卡（Avatar fallback + 跳转 /users/:id + bio 截断） |
| K2 | `K2` | `fix-p1-frontend-k2-write-author-reload` | 0cd7eaa | 40a96ce | B-P1-03 + B-P1-08 | Write.vue isDirty + onBeforeRouteLeave + beforeunload 双通道；AuthorProfile watch params.id + requestId 竞态版本号防晚到覆盖 |
| K3 | `K3` | `fix-p1-frontend-k3-social` | 5320846 | e92abb2 | B-P1-04 + B-P1-05 + B-P1-07 | Follow watch username immediate；点赞/收藏 CAS 锁 + `Math.max(old, 0)` 回滚不负数；WS `?token=${encodeURIComponent(rawToken)}` 方案 A |
| L1 | `L1` | `fix-p2-frontend-auth-consistency` | c72d43c *(注1)* | 14fa8d4 | B-P2-02 + B-P2-03 + B-P2-09 | 改密码成功强制 clearToken + `auth:logout` CustomEvent + `/login?reason=passwordChanged`；CommentPanel delete 后 total-- + emit('comment-deleted') 父级同步；跨 Tab storage 事件同步 Pinia |
| L2 | `L2` | `fix-p2-frontend-author-ux-swallow` | c72d43c *(注1)* | ea268f8 | B-P2-01 + B-P2-07 + B-P2-08 | 关注态用响应覆盖本地；uploadImage Fail-Fast 双校验（ALLOWED_MIME + 5MB）+ FILE_TOO_LARGE 常量；仅存 2 处合法静默 catch（已加注释门禁） |
| M1 | `M1` | `fix-p2-backend-dubbo-uniform-version` | a673aa2 | bf841c8 | C-P2-03 | 9 处 Dubbo 注解统一 version：Provider 4 + Consumer 5 → 常量化 DubboConstant.V1 + 拆 4 行（LineLength 合规） |
| M2 | `M2` | `fix-p2-backend-gateway-onlineuser` | 4620c4f | 313365c | C-P2-01 + C-P2-02 + C-P2-07 | 白名单 3 对路径对齐 + Auth 去 /auth 前缀嵌套；SaAuth 放行顺序 OPTIONS→白名单→token→强校验；在线用户 KEYS→RedisOperator.scanKeys(+NotLoginException 单 catch) |

> *注 1：L1/L2 两个 subagent 并行写前端同一批文件，Git 工作区合并后最终落在同一个主代码提交 `c72d43c`；两个 docs 回写提交（14fa8d4 / ea268f8）仍是独立的，每条 Issue 行都有自己的真实 hash 回写，不影响追溯。

### 3.2 后端**三条红线 100% 合规**的历史证据（Claude 别重新踩坑）

| 红线 | 历史踩坑（教训） | 现在「正确做法」 |
|---|---|---|
| **1. 0 @Autowired** | RedisOperator 类 Javadoc 里纯文本写 `@Autowired` → Checkstyle RegexpSinglelineJava 误匹配（Lint 规则是**全文禁止出现 `@Autowired` 字符串**，即使在注释里） | 文档里把 Autowired 改成纯文本「禁 Autowired」或 `{@code Autowired}`（Javadoc 外直接写中文描述）；任何注入用 `@RequiredArgsConstructor + final` 字段 |
| **2. 0 throw new RuntimeException** | Change D 一开始直接 `throw new RuntimeException("refresh expired")` → Checkstyle 红线；Auth 注册 Dubbo 失败如果不抛自定义异常 → 半条 user/user_role 写入脏数据 | 必须抛自定义异常（`throw new AuthException(BizCode.RPC_ERROR, "系统繁忙")`）+ 加 `@Transactional` 回滚；**写接口失败绝不吞** |
| **3. 0 catch(Exception\|Throwable)** | Change D RefreshToken 尝试 multi-catch：`catch (NonTransientDataAccessException \| RedisSystemException e)` → 父类子类并列=编译错误；Job SCAN 原 `catch (Exception e)` 兜底 → Checkstyle `Catch` 违规 | 必须**单 catch 最小异常类**：Redis→NonTransientDataAccessException；Dubbo→RpcException；Token→NotLoginException；DB 唯一→DuplicateKeyException。**永远不要并列 catch 父类和子类** |

---

## 4. 未完成 26 条问题逐项 + 推荐 Change N/O/P 拆分路线图

> ⭐ **关键依赖顺序**（直接引用 [spec.md#L688-L694](file:///d:/WorkSpace/Projects/sca-fullstack-lab/openspec/specs/project-audit-issues/spec.md#L688-L694)）：
> - A-P0-03 → 必须先 A-P1-03（**已完成 ✅**，所以剩余 A 项可随意并行）
> - C-P2-03 Dubbo version → 必须先于或同步于 C-P0-01（**已完成 ✅**）
> - C-P2-04 风控 Redis 互通 → 依赖 Change F RedisOperator（**已完成 ✅**，随时可做）

### 4.1 A 类（前端样式）· 未修 11 条

| ID | 优先级 | 问题原文 | 工时 | 推荐归组 | 一句话做法 |
|---|---|---|---:|---|---|
| A-P0-04 | 🔴 P0（漏项！Part A 第 11 行 Shortcut class 定义未用） | Shortcut 类定义后未使用，各页面自行组合样式 | 0.3d | **N2·A-P1 样式包**（或单独 N2a） | grep `class=".*shortcut"` 实际使用，若没用 → 删除 Shortcut 组件；若有零散 → 零散 div 替换为 `<Shortcut>`，或给现有 Shortcut 补全局 `app.use(globalComponent(Shortcut))` 注册 |
| A-P1-01 | 🟠 P1 | 卡片 padding 规范不统一（0/12/16/24 四档） | 0.5d | **N2·A-P1 样式包** | 统一 UnoCSS 语义类：列表/文章卡片 `p-4 (16px)`；内嵌子卡片 `p-3 (12px)`；裸容器无内容 `p-0`；后台表格卡 `p-2`；所有卡片换对应语义通道 |
| A-P1-02 | 🟠 P1 | 按钮尺寸与形态不统一，9 处 `!important` 滥用 | 0.5d | **N2·A-P1 样式包** | Button 统一 Naive `<n-button size="medium">` 对应高度；把 9 处 `!important` 全部去掉（应该是 Naive 样式选择器优先级不够 → 用 `:deep(.n-button {...})` 提升 scoped 内优先级，不用 important） |
| A-P1-04 | 🟠 P1 | Markdown 正文样式独立于设计体系，主题切换不响应 | 1d | P2 收尾（A-P2 整体包）或单独 Change Q1 | 新增 `@sca/ui/src/styles/markdown.scss`（对应 UnoCSS tokens）：正文 16px/行高 1.7/标题字号规范 + dark 主题 CSS var 响应；ArticleMarkdown.vue 里引入该 scss；同时 hljs 语法高亮颜色登记到 Token（解决 A-P2-05 顺便） |
| A-P1-05 | 🟠 P1 | 字号/字重规范不明确，标题/正文/辅助文本混用 | 0.5d | **N2·A-P1 样式包** | UnoCSS preset 里注册 `font-size: { 'body': '14px', 'body-lg': '16px', 'h1': '32px', ... }`；所有页面裸 `text-sm/text-base` 改为统一 body/h1/h2 语义 |
| A-P1-06 | 🟠 P1 | 分页位置不统一（后台管理居中/右对齐混用） | 0.2d | **N2·A-P1 样式包** | 统一规则：内容列表场景居中；后台管理表格底部右对齐。所有 `<n-pagination>` 外层 wrapper 加对应 class `justify-center` / `justify-end` |
| A-P2-01 | 🟡 P2 | z-index 层级混乱（z-10/20/25/30 混用） | 0.3d | **P2·A-P2 长尾包** | UnoCSS preset 注册层级 token：`zIndex: { 'modal': 1000, 'dropdown': 500, 'nav': 100, 'footer': 10, 'default': 1 }`；所有硬编码 z-xxx 改为 `z-modal/z-nav/...` |
| A-P2-02 | 🟡 P2 | 空态 py 间距不统一（py-8/16/24 三档） | 0.2d | **P2·A-P2 长尾包** | 统一：大面积空态 `py-24`；卡片内空态 `py-12`；表单下错误空态 `py-4`。新建 EmptyState.vue 组件封装（三档 size prop），所有空页面改用该组件 |
| A-P2-03 | 🟡 P2 | 响应式断点无规范（1023px/767px 硬编码） | 0.3d | **N2·A-P1 样式包**（或 P2） | UnoCSS 统一断点 `screens: { sm: '640px', md: '768px', lg: '1024px', xl: '1280px' }`（Tailwind 标准）；所有 `@media (max-width: 1023px)` 硬编码改为 `@apply lg:...` 或 `<div class="hidden lg:block">` 原子类 |
| A-P2-04 | 🟡 P2 | DashboardLayout 存在空 style 块 | 0.05d | **N2·A-P1 样式包**（顺手 2 分钟修） | 直接删 `<style></style>` 空块 |
| A-P2-05 | 🟡 P2 | 搜索高亮样式未登记至设计 Token | 0.1d | **P2·A-P2 长尾包**（或 P1-04 Markdown 同批） | 新增 `--color-search-highlight-bg = rgba(250,204,21,0.35)` + text 色；注册对应 UnoCSS `bg-search-highlight` 原子类；搜索结果页替换 inline style |

### 4.2 B 类（前端功能）· 未修 9 条（合计 ~2.5d）

| ID | 优先级 | 问题原文 | 工时 | 推荐归组 | 一句话做法 |
|---|---|---|---:|---|---|
| B-P2-04 | 🟡 P2 | 草稿/文章删除操作缺少二次确认提示 | 0.2d | **N1·B-P2 快关包**（6 条快关打包） | 删除按钮加 `<n-popconfirm>` + "确认删除这篇文章/草稿？此操作不可恢复。"；API 成功后 message.success + 路由回退；失败回滚 UI |
| B-P2-05 | 🟡 P2 | 监控页告警 Tab 切换未自动触发加载 | 0.1d | **N1·B-P2 快关包** | `watch(() => activeTab.value, (t) => t==='alerts' && !loaded.value && loadAlerts())` + 首次切换 immediate=false；不要 onMounted 一次性全拉（慢） |
| B-P2-06 | 🟡 P2 | 搜索页空关键字展示"未找到文章"误导用户 | 0.1d | **N1·B-P2 快关包** | computed 判空关键字：keyword.trim().length === 0 → `<div class="empty-search-hint">请输入关键字开始搜索</div>` 替代"未找到 0 条" |
| B-P2-10 | 🟡 P2 | 登出后整页刷新 `window.location.href = '/'` 过于粗暴 | 0.3d | **N1·B-P2 快关包** | 改为软重置：userStore.reset() + router.push('/') + window.scrollTo(0,0)；**如**有 WS 连接先 close()；**不用** reload |
| B-P2-11 | 🟡 P2 | 消息未读数仅路由变化刷新，新消息到达无实时更新 | 0.5d | P2 收尾（SSE/WS 通道，不建议并行） | 已有 WS 通道（B-P1-07 Monitor 交付），加一条消息类型 `type: 'notification:unread-count'`；NotificationService 收到 unread count push 时 emit；NavBar/Messages.vue 订阅该事件改 badge；同时新增 SSE 端点或在 monitor WS 中捎带（要确定通道，先探清当前 WS 端点是否已捎带 notification） |
| B-P2-12 | 🟡 P2 | 首页/搜索页无限滚动触发过于频繁，快速滚动并发请求 | 0.2d | **N1·B-P2 快关包** | useInfiniteScroll composable 加 **loading 锁**：`if (loading.value) return;`（调 API 前 loading=true，finally 中 false）；距离底部阈值 `300px`，不要 500px 太激进 |
| B-P2-13 | 🟡 P2 | useWebSocket 鉴权失败后无限重连无上限 | 0.2d | **N1·B-P2 快关包** | 在 useWebSocket scheduleReconnect 里加判断：若连续失败 >= 8 次或 onmessage 中收到**明确 401 Unauthorized 帧**（后端可发 JSON `{code:401}`）→ `manualClosed = true` 停止重连 + 弹 message.error("认证失效，请刷新重试")；用户刷新页面后计数清零 |
| B-P2-14 | 🟡 P2 | Markdown 渲染缺少 XSS 防护（DOMPurify/sanitize 未确认） | 0.3d | P2 收尾（安全相关，建议单独前置 O1 类后端后再做或并行） | 先探：ArticleMarkdown.vue 用的是什么渲染器？marked? markdown-it? 有没 already use DOMPurify？没的话加 `pnpm add dompurify` + types `@types/dompurify` → **import DOMPurify from 'dompurify'** → `v-html="DOMPurify.sanitize(html)"`；白名单允许 `class/id/href/src/target` 常用标签（别一刀切全禁导致样式崩）；pnpm typecheck + build 验证后**补一条 CI 漏扫测试 case：`<img src=x onerror=alert(1)>` 输入后保存 article 再渲染不弹框 |
| B-P2-15 | 🟡 P2 | 分页参数 page/size 边界校验缺失，用户可传负值 | 0.2d | **N1·B-P2 快关包** | 所有 `<n-pagination @update:page="(p) => p>=1 && (page=p)"`；或更稳：composable 内部封装 `usePageParams`：page = max(1, raw)；size = clamp(5, 10, 50)；后端也有 PageParam 校验，但前端先做用户友好 |

### 4.3 C 类（后端链路）· 未修 9 条（合计 ~3.0d）

| ID | 优先级 | 问题原文 | 工时 | 推荐归组 | 一句话做法 |
|---|---|---|---:|---|---|
| C-P2-04 | 🟡 P2 | 登录风控（auth 服务）与解锁（system 服务）Redis 数据不互通 | 0.5d | **O2·C-P2 重项包** | 探清：UserServiceImpl.unlock 与 AuthServiceImpl.loginFail 各自写的 key pattern 是否相同？若一致 → 保证两边 StringRedisTemplate serializer 相同（JdkSerializationRedisSerializer 不通用 → 统一 GenericJackson2JsonRedisSerializer）；若 key 不同 → 对齐前缀：`CacheKeyConstants.LOGIN_FAIL_COUNT + username`（common-core 定义）；**用 RedisOperator 读/写**（已有封装，不用再 try/catch）；T 通后解锁和计数跨服务读/写都一致 |
| C-P2-05 | 🟡 P2 | 网关缺少限流/熔断/全局超时/请求体大小限制配置 | 0.5d | **O2·C-P2 重项包** | 4 个过滤器/配置全部内置（不用新 Maven 包，SCG 自带）：① 限流：RedisRateLimiter（令牌桶）+ KeyResolver 用户 ID；② 熔断：Resilience4jCircuitBreaker（或 SCG 内置）；③ 全局超时：`spring.cloud.gateway.httpclient.connect-timeout=3000, response-timeout=PT5S`；④ 请求体大小：`spring.codec.max-in-memory-size=5MB`（与 B-P2-07 upload 5MB 双端对齐）；yaml 里加；加 3 条 curl 验收（大小超限=413；超时=504；单用户 100 QPS=429） |
| C-P2-06 | 🟡 P2 | MongoDB 未配置时抛 CONTENT_NOT_FOUND(404) 错误码误导运维 | 0.2d | **O1·C-P2 快关包**（5 条快关打包） | Mongo 相关 Service（如 MongoLogWriter? 审计日志写 Mongo）catch `MongoTimeoutException / MongoSocketOpenException / DataAccessResourceFailureException` 单 catch → 抛 `BizException(BizCode.SERVICE_UNAVAILABLE, "日志存储暂不可用")`（503 不是 404）；并 log.warn 告警；如果没 Mongo 时走「降级仅写 DB」双写模式（要对齐原设计：若无 Mongo，则仅存 MySQL 审计表，不报错也行，但不能 404） |
| C-P2-08 | 🟡 P2 | 专栏接口缺失但网关白名单已放行（ColumnsController 不存在） | 0.2d | **O1·C-P2 快关包** | **直接删白名单**：gateway application.yml 里 C-P2-01 修复时已移除（M2 subagent 报告中已删幽灵 `/columns/**`）→ **若 checklist 仍未勾是因为可能还有残留路由** → grep application.yml 全文确认；有就再删；**没有就直接勾** checklist 状态即可，不用写代码 |
| C-P2-09 | 🟡 P2 | 枚举元数据接口缺登录校验，公开/私有枚举边界未定义 | 0.2d | **O1·C-P2 快关包** | EnumController 拆两组：① `/api/system/enums/public/**`（genders/statuses/articleCategories 这些游客也看得到）→ 白名单已有放行；② `/api/system/enums/private/**`（角色/权限等级）→ 加 `@SaCheckLogin + @SaCheckPermission(RoleCode.ADMIN)`；**前端登录页/注册页用 public 组，后台管理用 private 组** |
| C-P2-10 | 🟡 P2 | Auth 服务缺少枚举元数据接口，前端登录页枚举来源不统一 | 0.3d | **O1·C-P2 快关包** | Auth 加 `EnumController`（只暴露 public：gender/userStatus/loginType）→ 路径 `/api/auth/enums/public/genders` 之类；前端登录页改从 auth 服务取（或继续用 system public 组也行，但要统一：要么登录页所有枚举全 auth，全后台管理全 system private）；**核心是不再让前端写死 gender = ['男','女']** |
| C-P2-11 | 🟡 P2 | UserController.uploadAvatar 与 FileController 上传逻辑职责重叠 | 0.3d | **O1·C-P2 快关包** | 保留 `FileController.upload`（公共上传中心 + 已限 5MB B-P2-07 对齐）；`UserController.uploadAvatar` 改为**先调 FileService.upload → DB 写 user.avatar 字段**，不再自己写 Multipart save 逻辑；删除 UserController 里自己的文件保存代码；前端 uploadImage（B-P2-07）统一调 `/api/system/files/upload`（L2 已改对路径，不要再改） |
| *(建议新增，spec 未列但实际需要)* | | C-P2-12 Refresh Token 白名单 JTI 黑名单（登出要立即使旧 RT 无效，当前 Change D 生成 refresh token 登出后仍能换新 AT） | 0.3d | **P2·后端收尾**（单独前置 O2 之后做） | RedisOperator 中新增 zset `refresh-blacklist:{jti}` → 登出时 `zadd jti ttl_expire_at_ms`；refresh 端点在签发新 AT/RT 前先 `!redisOperator.hasKey(RT_KEY + jti)` 或 zset score < now → 判登出 → 401；同时 Job 每分钟清理过期 jti（zremrangebyscore）；配合 C-P2-04 的 Redis 互通（两边都连同一个 Redis 就简单） |
| *(建议新增)* | | C-P2-13 详情页点赞/评论/收藏 后端也有 N+1（只修了 Follow 分页 C-P1-01） | 0.2d | **O1·C-P2 快关包**（顺手修） | ArticleController.page/详情 查 article.author 信息时不要 for 每篇 selectById，用 `userRpcService.getBriefByIds(authorIdSet)` 一次批量（B-P1-05/04 已用该接口）；参考 J1 FollowServiceImpl 批量模式 |

---

## 5. 核心开发规范（⭐ 重中之重 · 不遵循会被 Checkstyle/TSC 阻断）

### 5.1 OpenSpec Spec-Driven 流程（每个新 Change 必走）

```
Step 1: 读 issues-checklist.md 找到「⏳ 待处理」目标 Issue → 读 spec.md 该 Issue 的完整章节
        （spec.md 里有 WHEN-THEN 硬约束，如 A-P0-03→A-P1-03 顺序、Dubbo 要 version）
Step 2: 新建 openspec/changes/fix-<prio>-<scope>-<shortname>/ 目录（按历史命名规则）
        ⚠️ 目录名 = Change 代号，之后会写进 checklist「解决版本」列，别再改名
Step 3: 填「四件套」（参考 12 个已有 Change 直接复制模板改内容，最快）：
        - .openspec.yaml：必须写 schema: spec-driven + skip_specs: true + specs: [project-audit-issues]
        - proposal.md：Why（问题原文）/ What Changes / Capabilities（新增能力）/ Impact / Non-Goals
        - design.md：Context（读现有代码位置）+ Goals + Decisions (D1~D5) + 关键代码骨架 + 三章两拍 curl 验收
        - tasks.md：固定 10 步（断点恢复用）：T1 读 spec + T2 四件套 + T3 validate + T4 探代码 + T5 写 + T6 红线自检 + T7 质量门禁 + T8 验收 + T9 Git 双提交 + T10 输出报告
Step 4: openspec validate --changes <change-dir-name> （复数！单数=参数错直接 fail，Change D 踩过坑）
        必须输出 Validated 才写代码
Step 5: 写代码 → 门禁 → Git 双提交（见 5.2）→ checklist 改「✅ 已修复待验」+ 填真实 commit hash
```

### 5.2 Git 双提交规范（**严格双提交，禁止单 commit 混代码+文档**）

```
第 1 提交 (主代码) ·  首行格式：
{type}({scope}): [{IssueID}] 一句话摘要

Body：列具体做了几点（1./2./3.）；附交叉依赖；引用 spec.md 锚点；
      后端 Change 要附红线自检结果（0 @Autowired/...）
      例：feat(backend): [C-P2-04] 登录风控 Redis 互通，统一前缀 + GenericJackson2Json 序列化
      Body 示例：
        关联 Spec: openspec/specs/project-audit-issues/spec.md#c-p2-04
        1. CacheKeyConstants.LOGIN_FAIL_COUNT 前缀对齐（auth/system 都写这个）
        2. RedisConfig 统一 Jackson2 serializer，JDK 序列化跨服务 classNotFound 不再
        3. 全部走 RedisOperator，NonTransientDataAccessException 单 catch 降级 0 抛
        后端红线：0 @Autowired / 0 RuntimeException / 0 catch Exception

第 2 提交 (docs 回写) · 首行格式：
docs(checklist): [{IssueIDs}] 回写 {Change 名} + 关联 commit {7 位短 hash}

Body：描述状态从 ⏳→✅、实际工时、认领人、解决版本 Change 目录名、里程碑达成率更新
```

**Claude 千万别**："一个 commit 同时改 Java/Vue 和 checklist.md" —— 历史所有 38 条 Issue 都是双提交，**请保持一致**。

### 5.3 后端三条红线（Maven 编译期/Checkstyle 双校验，违反 = 编译不通过）

| # | 红线 | 正确写法模板 |
|---|---|---|
| 1 | ❌ 任何 `@Autowired`（即使在注释里） | ✅ 类上 `@RequiredArgsConstructor`（Lombok）+ 字段 `private final XxxService xxxService` |
| 2 | ❌ `throw new RuntimeException("xxx")` | ✅ 抛自定义异常：`throw new BizException(BizCode.XXX, "提示")`；写接口必须加 `@Transactional` 回滚 |
| 3 | ❌ `catch (Exception` 或 `catch (Throwable`；**也不能** `catch (Parent | Subclass` 父子并列编译错 | ✅ 单 catch 最小类：`catch (NonTransientDataAccessException re)` / `catch (RpcException re)` / `catch (NotLoginException)` |

### 5.4 后端 Checkstyle 高频违规（Claude 写代码前先记一遍，省 1 小时返工）

| Violation | 触发 | 修复 |
|---|---|---|
| **RegexpSinglelineJava：禁止出现 @Autowired** | 全文出现 `@Autowired` 字符串，含注释 | Javadoc 里写「自动注入」或纯中文描述；真要标注这个词写 `{@code Autowired}` 不加 `@` 符号 |
| **MagicNumber** | 方法体出现裸数字 | 提类常量 `private static final int SCAN_BATCH_DEFAULT = 200;`（RedisOperator 经典样例） |
| **LineLength > 120 char** | 一行太长（例如 Dubbo 四件套注解写一行） | 拆多行：@DubboReference(version = DubboConstant.V1, check = false, timeout = DubboConstant.DEFAULT_TIMEOUT, retries = 0) 每项单独一行 |
| **JavadocMethod** | 所有 public 方法缺 @param/@return | 补 Javadoc，每个参数一行，`@return` 说明（Mapper 方法/Controller 接口都必须写） |
| **Catch (粗粒度)** | catch Exception/Throwable | 单 catch 具体异常（红线 3 一样） |
| **UnusedImports** | 导入了但没用 | 直接删（Change J1/K1 过程中多次碰：例如 import StringRedisTemplate 后改用 RedisOperator 又忘记删） |

### 5.5 前端开发红线（TS strict + 设计 Token 化）

1. **TS strict：禁止 `any`**。真需要未知类型时写 `unknown` + `if (x instanceof Foo)` 收窄；catch 变量默认 `unknown`。
2. **禁止硬编码色值**（hex/rgba）：色必须用 UnoCSS 语义通道（text-brand / bg-danger-deep）或 `var(--color-like)` CSS var（Change I 交付的通道）；真要加新色先在 `packages/uno-preset/src/index.ts` 注册 token。
3. **禁止新增 npm 包**（除非 B-P2-14 XSS 引入 DOMPurify 这种刚需，且先 grep package.json 确认已无）；所有新增必须在 proposal/design.md 明确理由。
4. **禁止裸 catch**；所有 `catch` 必须命名异常变量（catch (err) 或 catch (_e) 合法；**catch {} 不合法**除非加注释 `// 静默合法：xxx`。
5. **Pinia 状态必须与 localStorage 双向同步**（涉及登录态/用户信息的），并监听 `storage` 事件跨 Tab（L1 已交付模板）；跨窗口动作（如改密码强制登出）发 `window.CustomEvent('auth:logout')` 本窗口也同步。
6. **乐观更新**（点赞/收藏/关注）必须 ① CAS 锁 `if (isLiking.value) return` + ② 存 old 值 + ③ 成功用响应覆盖 / 失败回滚 `Math.max(old, 0)` 不负数（K3 模板）。

---

## 6. 质量门禁标准命令（⭐⭐⭐ · 每条必跑）

### 6.1 后端 Maven（⚠️ 路径坑：根父 pom 只有 4 个一级子模块！`-pl` 必须传「相对 reactor 路径」）

**根目录切到后端：**
```powershell
cd d:\WorkSpace\Projects\sca-fullstack-lab\spring-cloud-alibaba
```

**常用模块 -pl 参数速查**（都用 `-am` 连依赖构建，不然 common 改了不会重新编译）：

| 目标 | 正确命令（完整 compile + checkstyle + test） |
|---|---|
| 只改 blog 服务 | `mvn -pl spring-cloud-services/spring-cloud-blog -am compile -DskipTests checkstyle:check -q` |
| 只改 system 服务 | `mvn -pl spring-cloud-services/spring-cloud-system -am compile -DskipTests checkstyle:check -q` |
| 改 gateway + 鉴权 | `mvn -pl spring-cloud-gateway,spring-cloud-common/spring-cloud-common-sa-token -am compile -DskipTests checkstyle:check -q` |
| 改 auth + Dubbo + common-redis（最全） | `mvn -pl spring-cloud-auth,spring-cloud-common/spring-cloud-common-redis,spring-cloud-common/spring-cloud-common-dubbo -am compile -DskipTests checkstyle:check -q` |
| 后端所有微服务+公共模块（大回归，10 分钟） | `mvn -pl spring-cloud-auth,spring-cloud-gateway,spring-cloud-services/spring-cloud-blog,spring-cloud-services/spring-cloud-system,spring-cloud-services/spring-cloud-monitor -am compile -DskipTests checkstyle:check -q` |
| 只跑指定模块测试 | `mvn -pl spring-cloud-auth -am test`（一般 `-DskipTests`，因为跑测试慢，最后回归再跑） |

> ⚠️ **错误示例（会报"找不到项目"）**：`mvn -pl spring-cloud-blog -am ...` ❌（blog 不是一级子模块）。必须写 `spring-cloud-services/spring-cloud-blog`！

### 6.2 前端 pnpm

```powershell
cd d:\WorkSpace\Projects\sca-fullstack-lab\vue-web-ui
pnpm install --frozen-lockfile   # 首次或 lockfile 变了
pnpm typecheck                   # ⭐ 最快静态检查（vue-tsc --noEmit），必须 0 error
pnpm build                       # 真正打产物，20~35s，能发现 UnoCSS 未解析 class / 循环引用等 typecheck 漏的问题
pnpm lint                        # 目前 ESLint v9 缺 eslint.config.js，exit 2 属历史遗留，不是你的锅，可忽略；但 typecheck/build 必须过
```

### 6.3 三章两拍 curl 验收模板（写设计文档 tasks.md T8 直接抄）

```
【第 1 拍：前置条件】
1. 启 DB + Nacos + Redis（若验证 Redis 降级，先停 Redis）
2. 启 gateway (9002) + auth (900x) + blog/system 对应微服务
3. 获取 AT: `$AT = (login 返回 token)`

【第 2 拍：正向】
curl -s -H "Authorization: Bearer $AT" http://localhost:9002/api/xxx/xxx | ConvertFrom-Json | ConvertTo-Json -Depth 3
# 断言 code == 200

【第 3 拍：负向 1（权限/鉴权）】
curl -s -X POST http://localhost:9002/api/xxx/manage-kickout/1 | ConvertFrom-Json
# 断言 code == 21009 (AUTH_TOKEN_MISSING)

【第 4 拍：负向 2（参数错）】
curl -s -H "Authorization: Bearer $AT" "http://localhost:9002/api/xxx/page?page=-1&size=abc" | ConvertFrom-Json
# 断言 code == 10003 (PARAM_TYPE_ERROR)

【第 5 拍（可选·降级）】
停 Redis 后再跑正向 1 次
# 断言仍 code == 200，不报 500（RedisOperator 降级）
```

---

## 7. Windows PowerShell 5 环境注意事项（⭐ 必看 · 避免 80% 低级错误）

1. **命令分隔符**：**禁止 `cd xxx && npm i`**，PS5 不支持 &&/||。改：`cd xxx; npm.cmd i`
2. **脚本后缀用 .cmd**：执行 npm/pnpm/npx 一律加 `.cmd`（`pnpm.cmd install`），否则触发 `PSSecurityException`（禁止 .ps1 未签名）；**Trae 内置的 RunCommand 有些终端会自动找，但写命令时显式加 .cmd 永远稳**。
3. **Git 命令加 `--no-pager`**：避免 Git 调 less 进入交互导致命令挂死：`git --no-pager log --oneline -n 10`
4. **curl ≠ 真 curl**：PS 的 curl 是 `Invoke-WebRequest` 的别名，参数完全不兼容。要发 HTTP 请求用：
   - `Invoke-RestMethod -Uri "http://xxx" -Method POST -Headers @{ Authorization = "Bearer $at" } -Body $body`（推荐，自动 ConvertFrom-Json）
   - 或加 `-UseBasicParsing`：`Invoke-WebRequest -UseBasicParsing ...`
5. **路径分隔符反斜杠 `\`**：CD / Copy-Item / Join-Path 都要用 `\`；但本文档的 file:// 链接给的是 `/`（内部 IDE 跳转需要），实际敲命令时请自己改成 `\`。
6. **创建目录用** `New-Item -ItemType Directory -Force -Path "d:\new\path"`（不用 `mkdir -p`）
7. **长输出截断**：所有 git diff/mvn 输出长的加 `| Select-Object -First 50` / `Out-String -Width 300`，不然 Path 被 PowerShell 换行对齐截断看起来像错。
8. **变量前缀 $**：`$at = "xxx"`；环境变量 `$env:GIT_PAGER = "cat"`（避免 git pager 挂死 100% 用这个）。

---

## 8. AI 断点恢复机制（每个 Change 自带四件套）

### 8.1 四件套作用（5 分钟从断点恢复，不用重开对话）

- `.openspec.yaml`：变更唯一标识 + 关联 spec
- `proposal.md`：变更目的（Why/What/Impact）—— 断点回来第一件读这个
- `design.md`：**关键决策记录**（包括已选的方案、为什么不选别的，Claude 回来不要推翻重做已决定的）
- `tasks.md`：**进度打勾表**（标准 10 步），断点回来直接找「最后未勾的项」继续

### 8.2 tasks.md 标准 10 步模板（新建 Change 直接复制，前序 12 个 Change 都这么写）

```
# Tasks for Change XXX (fix-...)
## 10 步断点恢复流程
- [ ] T1 读 spec.md 对应章节 + 读 issues-checklist.md 目标行状态  ⏳→🔄
- [ ] T2 建 openspec/changes/xxx 四件套骨架
- [ ] T3 openspec validate --changes xxx 必须 Validated
- [ ] T4 探查：grep 相关代码真实位置 → 列修改点清单
- [ ] T5 写代码：遵循后端三条红线 / 前端 TS strict / RedisOperator 统一封装 / Dubbo version
- [ ] T6 红线自检：grep @Autowired / throw new RuntimeException / catch Exception 全 0；前端 any 0；硬编码色 0
- [ ] T7 质量门禁：对应模块 mvn compile checkstyle / pnpm typecheck build → 0 violation
- [ ] T8 三章两拍验收（写进 tasks.md 里贴结果）
- [ ] T9 Git 双提交：主代码 → docs checklist 回写；真实 commit hash 填回 checklist 行
- [ ] T10 输出交付报告（给主 Agent）：commit pair / 修改文件 / SQL 次数或其他指标 / 失败项列表
```

### 8.3 已有 Change 四件套路径索引（12 个）

见 [附录 11 表](#11-附录-1所有已完成-change-四件套目录--commit-hash-映射表)。后续 Claude Code 新建 Change N~P 全部按同级目录创建即可。

---

## 9. 关键代码锚点索引（快速定位 · 节省 30% grep 时间）

### 9.1 后端（Java）

| 功能 | 路径 | 关键行 |
|---|---|---|
| **⭐ RedisOperator（所有 Redis 统一入口）** | [RedisOperator.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-redis/src/main/java/com/xytang/common/redis/util/RedisOperator.java#L1-L380) | 全文！`get/set/getAndDelete/increment/decrement/hasKey/delete/expire/sAdd/sRemove/sMembers/scanKeys/execute` 16 个方法；全部 `NonTransientDataAccessException` 单 catch |
| **DubboConstant（version/timeout/retries 统一常量）** | [DubboConstant.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-core/src/main/java/com/xytang/common/core/constant/DubboConstant.java#L1-L40) | V1 / DEFAULT_TIMEOUT(3000) / WRITE_RETRIES(0) / READ_RETRIES(2) |
| **全局异常处理器（补 6 类异常）** | [GlobalExceptionHandler.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-web/src/main/java/com/xytang/common/core/exception/GlobalExceptionHandler.java#L1-L260) | 12 类 catch，从小到大写（先 Bind/MANV→404→405→DupKey→Rpc→Business 兜底） |
| **网关鉴权过滤器（白名单判断顺序是灵魂）** | [SaAuthWebFilter.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-gateway/src/main/java/com/xytang/gateway/filter/SaAuthWebFilter.java#L70-L145) | filter 三步：OPTIONS 放行 → isIgnorePath lenient（过期 token 降级游客） → 非白名单强校验 |
| **网关三 GlobalFilter（Trace/Path/Log）** | [TraceIdGlobalFilter.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-gateway/src/main/java/com/xytang/gateway/filter/TraceIdGlobalFilter.java#L15-L50) / [PathSanitizer](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-gateway/src/main/java/com/xytang/gateway/filter/PathSanitizerGlobalFilter.java) / [RequestLog](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-gateway/src/main/java/com/xytang/gateway/filter/RequestLogGlobalFilter.java) | Ordered 值分别 +10/+5/+100（Path 最早） |
| **网关白名单 + 路由配置（常修文件）** | [gateway application.yml](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-gateway/src/main/resources/application.yml#L60-L110) | 所有 filter 声明都在这；**每加一条新路由必须检查白名单 vs StripPrefix=2 的路径关系**（C-P2-01 教训） |
| **权限 Dubbo Consumer（套兜底模板的参考代码）** | [StpInterfaceImpl.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-satoken/src/main/java/com/xytang/common/satoken/stp/StpInterfaceImpl.java#L35-L125) | @DubboReference 四件套模板 |
| **Stp 权限缓存驱逐（Change B 原始 NonTransientDataAccessException 模板）** | [PermissionCacheEvictor.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-common/spring-cloud-common-satoken/src/main/java/com/xytang/common/satoken/cache/PermissionCacheEvictor.java#L15-L70) | 所有 Redis catch 都可以直接抄 catch 块 warn 日志格式 `[Redis] op=get key={} cause={}` |
| **Auth 服务改密码后去跨库 JOIN（Change G 核心交付）** | [AuthServiceImpl.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-auth/src/main/java/com/xytang/auth/service/impl/AuthServiceImpl.java#L60-L128) | getRoleCodesSafe / getDefaultUserRoleIdWithCache（带 1h 本地缓存 volatile + RpcException 回滚） |
| **在线用户 SCAN（非 KEYS 参考）** | [StatsServiceImpl.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/src/main/java/com/xytang/system/service/impl/StatsServiceImpl.java#L90-L112) | C-P2-07 交付，C-P2-12 JTI 黑名单的 ZSCAN 也可以参考这个单 catch 模式 |
| **Follow 分页去 N+1（GROUP BY 样板）** | [FollowMapper.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/mapper/FollowMapper.java#L30-L75) + [FollowServiceImpl.java](file:///d:/WorkSpace/Projects/sca-fullstack-lab/spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/service/impl/FollowServiceImpl.java#L120-L180) | IN + GROUP BY 替代逐用户 COUNT |

### 9.2 前端（Vue/TS）

| 功能 | 路径 | 关键行 |
|---|---|---|
| **401 刷新队列（Change E 核心交付）** | [packages/api/src/request.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/packages/api/src/request.ts#L1-L240) | `isRefreshing` 锁 + `pendingRequests` 队列 + failPendingRequestsAndRedirect；所有改网络层必先读这个 |
| **登录态 Pinia + localStorage 双写 + cross-tab storage** | [src/stores/user.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/stores/user.ts#L1-L120) + [main.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/main.ts#L55-L80) | storage 事件 + `auth:logout` CustomEvent 双通道；加新状态字段必须同步双写逻辑 |
| **路由守卫（鉴权）** | [src/router/index.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/router/index.ts#L220-L255) | `(meta.requiresAuth \|\| startsWith('/messages'))` 双保险；新路由 meta 写 requiresAuth=true |
| **Login FormRules 模板（Naive UI 校验）** | [src/views/Login.vue](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/views/Login.vue#L60-L110) | 账号/密码/验证码 6 条 rules；新增表单都按 `<n-form :rules>` 写法走，别写手动 if |
| **设计 Token（UnoCSS preset）** | [packages/uno-preset/src/index.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/packages/uno-preset/src/index.ts#L50-L140) | 所有新色注册进 `theme.colors`；`buildColorVarsCSS()` 生成 :root CSS var；preflight 注入全局；A-P1-01/02/05/06 都改这 |
| **点赞/收藏 CAS 回滚不负数** | [src/components/ArticleCard.vue#L120-L150](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/components/ArticleCard.vue#L120-L150) / 同 CommentPanel.vue / ArticleDetail.vue | isLiking 锁 → old = value → 乐观 ++ → 成功响应覆盖 → 失败 `Math.max(old,0)` |
| **写文章离开确认（双通道 onBeforeRouteLeave + 浏览器 beforeunload）** | [src/views/Write.vue#L25-L55](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/views/Write.vue#L25-L55) | onMounted addEventListener；onBeforeUnmount removeEventListener 配对注销防内存泄漏 |
| **作者主页 id 变化重加载 + 竞态版本号** | [src/views/AuthorProfile.vue#L35-L70](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/src/views/AuthorProfile.vue#L35-L70) | `requestId` 闭包捕获 + await 返回后比对；晚到响应直接丢弃；所有参数 id 驱动的页面都加这个 pattern |
| **useWebSocket 指数退避重连** | [packages/composables/src/useWebSocket.ts#L65-L90](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/packages/composables/src/useWebSocket.ts#L65-L90) | 1s→2s→4s→8s 封顶；onopen 清零 retryAttempts；B-P2-13 连续 8 次失败停重连加在这 |
| **上传 5MB Fail-Fast** | [packages/api/src/services/file.ts](file:///d:/WorkSpace/Projects/sca-fullstack-lab/vue-web-ui/packages/api/src/services/file.ts#L10-L50) | ALLOWED_IMAGE_MIME + UPLOAD_ERR_TOO_LARGE / INVALID_TYPE 常量，调用方 catch 两个常量分 message |

---

## 10. 下一阶段推荐执行顺序（Claude Code 按此顺序走 = 最快通关）

> 目标：**三波并行 → 预计关闭率 38+21=59 → 92%**；剩余 5 条（A-P1-04 Markdown 1d + B-P2-11 实时未读数 0.5d + C-P2-04/05/12 重项 1.1d）独立收尾，大概再用 2.6 人天。

### ✅ 第一波：Change N（2 并行 · 快关 5+6 条 = 11 条）+ Change O（2 并行 · 快关 5+4 条 = 9 条）→ 共 20 条关闭 1 天搞定？

#### 🟢 Change N1 = `fix-p2-frontend-bp2-quick-close`（B-P2-04/05/06/10/12/13/15 共 7 条快关）
- Issues 打包：B-P2-04 删除二次确认 + 05 监控告警懒加载 + 06 空关键字提示 + 10 软重置登出 + 12 无限滚动 loading 锁 + 13 WS 失败停重连 + 15 分页 clamp
- 预计工时：~1.2d（都是 UI 小改动，互相无冲突）
- 门禁：pnpm typecheck + build

#### 🔵 Change N2 = `fix-p1-frontend-a1-style-unify`（A-P1-01/02/03/05/06 + A-P2-03/04 共 7 条样式）
- 注意 A-P1-04（Markdown 主题）*不要包含*，单独放 P2
- 打包：卡片 padding / 按钮尺寸删 !important + UnoCSS 屏幕断点注册统一 + 删空 `<style>` 块 + Shortcut 类实际用/删除（A-P0-04）
- 门禁：pnpm build 后截图对比「首页/详情/登录/后台」4 张，pixelmatch ≤3%（同 Change I A-P0-03 验收）

#### 🟡 Change O1 = `fix-p2-backend-cp2-quick-close`（C-P2-06/08/09/10/11 + C-P2-13 共 6 条后端快关）
- 打包：C-P2-06 Mongo 503 不 404 + 08 删白名单幽灵 columns + 09 枚举 public/private 拆 + 10 Auth 加枚举 + 11 上传逻辑去重（UserController 调 FileService）+ 13 详情页点赞作者 IN 批量
- 门禁：对应模块 `mvn compile checkstyle`

#### 🔴 Change O2 = `fix-p2-backend-cp2-heavy`（C-P2-04/05 + C-P2-12 提前塞这波，3 条重项一次做）
- 打包：04 风控 Redis 序列化 + 前缀互通；05 网关限流/熔断/全局 3000ms+5MB；加 C-P2-12（Refresh Token JTI 黑名单 zset，顺带做掉省得收尾）
- 门禁：`mvn -pl spring-cloud-gateway,spring-cloud-auth,spring-cloud-services/spring-cloud-system,spring-cloud-common/spring-cloud-common-redis -am compile checkstyle:check -q`
- 三章两拍写进 tasks.md（单用户 100/s = 429；登出后旧 refresh 调 refresh 端点 = 401；超 6MB 文件传 = 413 Payload Too Large）

### ✅ 第二波：Change P1 + P2（2 并行 · 剩余 6 条长尾款）
- **Change P1 = A-P1-04 Markdown 主题 + A-P2 5 条长尾**（z-index 统一 / empty-state 组件 / 响应式断点 / 搜索高亮 token / Shortcut 类若 N2 没关）
- **Change P2 = B-P2-11 实时未读数 WS/SSE + 回归测试**（WS 捎带 unread_count 推送 + 组件订阅 + 整个回归跑一遍 typecheck/build / mvn compile 全量）

做完 2 波后 checklist 预计 ✅ 59/64，剩 5 条就是真正「设计决策 / 额外通道引入」的真长尾款（如 B-P2-11 如果后端没有 SSE 通道还要后端加就拖到第 14 天）。

### 🎯 里程碑（Claude 每波结束都更新这两行）：
- D11-14 目标 3d：第一波 1d / 第二波 1d / 尾款 1d → 100% 关闭率
- **每日目标**：每天提交 ≥ 4 个 Change（2 并行 × 双提交 = 8 commits）

---

## 11. 附录 1：所有已完成 Change 四件套目录 + commit hash 映射表

| Change | openspec/changes/xxx 路径 | 主代码 commit（7 位短 hash） | docs commit |
|---|---|---|---|
| A (security) | `openspec/changes/fix-p0-security-permissions` | 5d95f08 | (与 B 合并) |
| B/C (cache+dubbo) | `openspec/changes/fix-p0-cache-dubbo` | ... | ... |
| D (refresh token) | `openspec/changes/fix-p1-backend-refresh-token` | ae4c9b6 | ... |
| E (frontend refresh) | `openspec/changes/fix-p0-frontend-token-refresh` | 3bbfc6a | 5a9e0f4 |
| **F (RedisOperator · 最核心 必看 design.md)** | `openspec/changes/fix-p1-backend-redis-operator` | 12f4ae0 | c1b7ea1 |
| **G (Auth 去直连 · 架构解耦)** | `openspec/changes/fix-p0-auth-decouple-system` | 0e5af88 | d8bc4d3 |
| H (D6-7 baseline) | `openspec/changes/fix-p1-backend-d67-baseline` | 930feb6 | f1dd899 |
| I (前端 Token 化) | `openspec/changes/fix-p0-frontend-tokenize` | 25c2e7f | f6448e5 |
| J1 (Follow N+1) | `openspec/changes/fix-p1-backend-follow-nplusone` | 5b24027 | b1797b5 |
| J2 (Gateway GlobalFilter) | `openspec/changes/fix-p1-backend-gateway-globalfilter` | fab0be6 | d39562c |
| J3 (Messages 鉴权) | `openspec/changes/fix-p1-frontend-messages-auth` | 63dbb94 | fb543ae |
| K1 (Login + Author 信息) | `openspec/changes/fix-p1-frontend-k1-login-author` | dfa473f | (合并到 K) |
| K2 (写文章 + Author reload) | `openspec/changes/fix-p1-frontend-k2-write-author-reload` | 0cd7eaa | 40a96ce |
| K3 (Social 3 项) | `openspec/changes/fix-p1-frontend-k3-social` | 5320846 | e92abb2 |
| L1 (Auth 一致性) | `openspec/changes/fix-p2-frontend-auth-consistency` | c72d43c | 14fa8d4 |
| L2 (AuthorUX + 吞异常) | `openspec/changes/fix-p2-frontend-author-ux-swallow` | c72d43c | ea268f8 |
| M1 (Dubbo version) | `openspec/changes/fix-p2-backend-dubbo-uniform-version` | a673aa2 | bf841c8 |
| M2 (网关 + 在线用户) | `openspec/changes/fix-p2-backend-gateway-onlineuser` | 4620c4f | 313365c |
| N1 (B-P2 快关 7 条) | `openspec/changes/fix-p2-frontend-bp2-quick-close` | 64f8f2c | 624e4c1 |
| N2 (样式统一 6 条) | `openspec/changes/fix-p1-frontend-a1-style-unify` | 349d615 | 2f2abb7 |
| O1 (后端快关 6 条) | `openspec/changes/fix-p2-backend-cp2-quick-close` | 26eb464 | 82552c7 |
| O2 (网关重项 3 条) | `openspec/changes/fix-p2-backend-cp2-heavy` | f65dbed | 5093229 |
| P1 (A 类长尾 4 条) | `openspec/changes/fix-p1-frontend-a1-p2-longtail` | a07c118 | 7b5535c |
| P2 (SSE 未读数 + XSS) | `openspec/changes/fix-p2-frontend-notification-realtime` | b64c33e | d8a528f |

---

> 📜 **最后一句话交接咒语**（Claude Code 每次开新项目都默念一遍）：
> 「每个 Change = 四件套 + validate + Git 双提交；后端 3 红线；前端 TS strict + 语义 Token；改前读 design.md 决策、改后跑门禁、最后回写 checklist ✅ + 真 hash」。
>
> 交接人：Trae AI · 2026-08-12 · 若本交接文档有任何遗漏/错误，直接改本文档 Ln 修正（也走 Git 提交规范 `docs(handover): update xxx`）。
