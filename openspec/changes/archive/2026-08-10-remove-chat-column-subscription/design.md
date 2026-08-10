# Design: 移除私信、专栏、订阅功能

## Context

当前 blog 服务（`spring-cloud-blog`）承载了超出学习目标的社交能力：私信（WebSocket 实时聊天 + 关注校验 + 条数限制）、专栏与专栏订阅、RSS 订阅（仅规格未实现）。这些能力与核心学习目标（文章发布/浏览/评论/收藏）无直接关联，且引入大量维护成本（WebSocket 连接管理、未读计数、双向关注校验等）。参见 proposal.md — Why 的动机说明。

删除范围涉及三层：后端代码（chat/column 相关类）、数据库脚本（表/菜单/种子）、前端（视图/组件/API/路由/类型）。规格层需同步移除或修改 6 个能力域。

## Goals / Non-Goals

**Goals:**
- 彻底删除私信、专栏、专栏订阅、RSS 订阅的前后端代码与规格定义
- 保留关注、用户主页、收藏、浏览历史、评论功能，且不引入回归
- 保持初始化 SQL 脚本与代码、规格一致（同一数据源）

**Non-Goals:**
- 不迁移、不归档已产生的私信/专栏存量数据（仅从初始化脚本移除定义）
- 不重写保留功能（Follow/Favorite/BrowseHistory/Comment）
- 不引入新的消息通知事件类型或调整其余五类事件行为

## Decisions

**D1: 私信/专栏代码直接删除，而非保留废弃**

删除 `com.xytang.blog` 下全部 chat/column 相关类（controller/service/mapper/entity/dto/vo/config/ws），不保留兜底实现或兼容适配层。理由：功能移除后无任何消费方，保留只会增加代码面与学习噪声（本项目以代码简洁易懂为第一目标）。替代方案（保留但标注 deprecated）被否：与"学习项目追求简单"目标冲突。

**D2: 数据库侧从初始化脚本移除定义，不处理存量数据**

从 `05-sca-blog-tables.sql` 删除 `blog_chat_conversation`/`blog_chat_message`/`blog_column`/`blog_column_subscribe` 表定义，从 `07-sca-seed.sql` 删除专栏种子，从 `04-sca-system-tables.sql` 删除「专栏管理」「订阅/我的订阅」菜单项。已运行实例中的存量数据由用户自行决定清理，本变更不提供数据迁移脚本。理由：学习项目初始化脚本与代码是唯一事实源，存量数据无保留价值。替代方案（提供 DROP 迁移脚本）被否：非生产系统，过度设计。

**D3: 消息通知仅移除"订阅专栏"事件类型，其余五类不受影响**

`blog_message` 表的 `event_type` 仅移除 `SUBSCRIBE_COLUMN` 枚举值，`message-notification` 规格同步改为五类事件；既有的订阅通知消息数据不处理（与 D2 一致）。理由：评论/回复/点赞/收藏/关注事件保留，改动面最小。

**D4: 前端按「组件 → 路由 → 菜单 → 类型/API」四层收敛删除**

先删独立页面组件（`Chats.vue`、`Subscriptions.vue`、`dashboard/Columns.vue`、`dashboard/Subscriptions.vue`、`ColumnCard.vue`），再清理路由表与 `NavBar.vue` 入口图标，随后清理 `article.ts`/`chat.ts`/`social.ts`/`blog.ts` 类型与菜单数据。理由：前端依赖关系为「菜单→路由→组件」，反向删除可避免编译残留引用。通用的 `useWebSocket.ts` 封装保留（Monitor 监控复用），仅删除 chat 专用 `useChatSocket.ts`。

**D5: 保留功能边界确认**

关注（Follow）、收藏（Favorite）、浏览历史（BrowseHistory）、评论（Comment）相关代码与菜单项不动；`dashboard/Follows.vue` 仅移除「我订阅的专栏」Tab，保留「我关注的人/关注我的人」两个 Tab。理由：proposal 已明确保留范围。

## Risks / Trade-offs

- [前端残留引用导致编译失败] → 按 D4 的「组件→路由→菜单→类型」顺序删除，删除后执行 `pnpm typecheck` 与 `pnpm build` 验证；使用 Grep 全仓检索 `chat`/`column`/`subscribe` 关键词确保无残留
- [后端 checkstyle 或编译失败（删除类后 import 残留）] → 删除后执行 `mvn clean compile -pl spring-cloud-blog -am` 验证；全仓 Grep 检索 `Chat`/`Column`/`Subscribe` 类名
- [消息通知中既有 SUBSCRIBE_COLUMN 历史数据影响展示] → 前端 `Messages.vue` 对未知事件类型做兜底展示（不崩溃），既有数据量小、可接受
- [网关路由残留导致 404 或误路由] → 删除 chat-ws 路由后检查 `application.yml` 无 `/ws/chat` 引用

## Migration Plan

1. 后端：删除 blog 服务 chat/column 相关类 → `mvn clean compile` 验证
2. 数据库：从初始化脚本移除表/种子/菜单定义，保持与代码一致
3. 网关：删除 chat-ws 路由
4. 前端：按 D4 顺序删除组件/路由/菜单/类型，补充 `Messages.vue` 未知事件兜底
5. 规格：删除 `direct-message`/`chat-migration` 能力域，修改 `blog-domain`/`user-center`/`message-notification`/`blog-service-consolidation` 的 delta 应用至主 spec
6. 验证：后端编译 + 前端 typecheck/build + 全仓 Grep 无残留

回滚策略：本变更为纯删除，回滚即恢复 git 历史对应提交；无数据迁移，回滚安全。

## Open Questions

无。