# 项目全面排查 - 问题跟踪清单（Checklist）

> 📋 **用途**：此表格用于每日站会快速同步问题推进状态，可直接粘贴到飞书多维表/Jira/Linear。点击「问题编号」跳转 spec.md 对应章节查看完整修复方案。
>
> 🗓️ **更新频率**：每周一更新一次 P0/P1，月底全量扫描。

---

## Part A: 前端样式优化类（15 项）

| 编号 | 优先级 | 问题标题（点击跳转） | 预计工时 | 状态 | 实际工时 | 认领人 | 关联 PR / Commit | 解决版本 | 验收通过 |
|------|--------|---------------------|----------|------|----------|--------|------------------|----------|----------|
| [A-P0-01](spec.md#a-p0-01) | 🔴 P0 | 布局顶栏视觉割裂：DefaultLayout vs PublicLayout 顶栏不统一 | 0.5d | ✅ 已修复待验 | 0.4 | Trae | a963143 | fix-p0-frontend-layouts | ⬜ |
| [A-P0-02](spec.md#a-p0-02) | 🔴 P0 | DashboardLayout 双重卡片嵌套导致边框过厚 | 0.3d | ✅ 已修复待验 | 0.25 | Trae | a963143 | fix-p0-frontend-layouts | ⬜ |
| [A-P0-03](spec.md#a-p0-03) | 🔴 P0 | 硬编码颜色泛滥 60+ 处，设计 Token 架空 | 2d | ✅ 已修复待验 | 2d | Trae | 25c2e7f | fix-p0-frontend-tokenize | ⬜ |
| [A-P0-04](spec.md#a-p0-04) | 🔴 P0 | Shortcut 类定义后未使用，各页面自行组合样式 | 0.5d | ✅ 已修复待验 | 0.35 | Trae | a963143 | fix-p0-frontend-layouts | ⬜ |
| A-P1-01 | 🟠 P1 | 卡片 padding 规范不统一（0/12/16/24px 四档） | 0.5d | ✅ 已修复待验 | 0.4d | Claude | 349d615 | fix-p1-frontend-a1-style-unify | ⬜ |
| A-P1-02 | 🟠 P1 | 按钮尺寸与形态不统一，9 处 !important 滥用 | 0.5d | ✅ 已修复待验 | 0.2d | Claude | 349d615 | fix-p1-frontend-a1-style-unify | ⬜ |
| A-P1-03 | 🟠 P1 | 功能色缺失 Token 定义（点赞/删除/登录渐变/统计卡） | 0.3d | ✅ 已修复待验 | 0.3d | Trae | 25c2e7f | fix-p0-frontend-tokenize | ⬜ |
| A-P1-04 | 🟠 P1 | Markdown 正文样式独立于设计体系，主题切换不响应 | 1d | ✅ 已修复待验 | 0.8d | Claude | a07c118 | fix-p1-frontend-a1-p2-longtail | ⬜ |
| A-P1-05 | 🟠 P1 | 字号/字重规范不明确，标题/正文/辅助文本混用 | 0.5d | ✅ 已修复待验 | 0.4d | Claude | 349d615 | fix-p1-frontend-a1-style-unify | ⬜ |
| A-P1-06 | 🟠 P1 | 分页位置不统一（后台管理场景居中/右对齐混用） | 0.2d | ✅ 已修复待验 | 0.1d | Claude | 349d615 | fix-p1-frontend-a1-style-unify | ⬜ |
| A-P2-01 | 🟡 P2 | z-index 层级混乱（z-10/z-20/z-25/z-30 混用） | 0.3d | ✅ 已修复待验 | 0.2d | Claude | a07c118 | fix-p1-frontend-a1-p2-longtail | ⬜ |
| A-P2-02 | 🟡 P2 | 空态 py 间距不统一（py-8/16/24 三档） | 0.2d | ✅ 已修复待验 | 0.2d | Claude | a07c118 | fix-p1-frontend-a1-p2-longtail | ⬜ |
| A-P2-03 | 🟡 P2 | 响应式断点无规范（1023px/767px 硬编码） | 0.3d | ✅ 已修复待验 | 0.3d | Claude | 349d615 | fix-p1-frontend-a1-style-unify | ⬜ |
| A-P2-04 | 🟡 P2 | DashboardLayout 存在空 style 块 | 0.05d | ✅ 已修复待验 | 0.05d | Claude | 349d615 | fix-p1-frontend-a1-style-unify | ⬜ |
| A-P2-05 | 🟡 P2 | 搜索高亮样式未登记至设计 Token | 0.1d | ✅ 已修复待验 | 0.1d | Claude | a07c118 | fix-p1-frontend-a1-p2-longtail | ⬜ |
| **小计** | | **15 项** | **7.75d** | | | | | | **0/15** |

---

## Part B: 前端功能修复类（25 项）

| 编号 | 优先级 | 问题标题（点击跳转） | 预计工时 | 状态 | 实际工时 | 认领人 | 关联 PR / Commit | 解决版本 | 验收通过 |
|------|--------|---------------------|----------|------|----------|--------|------------------|----------|----------|
| [B-P0-01](spec.md#b-p0-01) | 🔴 P0 | 动态路由兜底直接重定向 / 导致首次注册时序竞争 | 0.3d | ✅ 已修复待验 | 0.4 | Trae | a963143 | fix-p0-frontend-layouts | ⬜ |
| B-P0-02 | 🔴 P0 | 菜单拉取失败时子路由不存在导致重定向死循环 | 0.2d | ✅ 已修复待验 | 0.2 | Trae | a963143 | fix-p0-frontend-layouts | ⬜ |
| B-P0-03 | 🔴 P0 | Token 刷新机制完全缺失，过期后只能重登录 | 1d | ✅ 已修复待验 | 1.0 | Trae | 3bbfc6a | fix-p0-frontend-token-refresh | ⬜ |
| [B-P0-04](spec.md#b-p0-04) | 🔴 P0 | 用户管理删除操作 NPopconfirm 逻辑错误，易误删 | 0.2d | ✅ 已修复待验 | 0.3 | Trae | 5d95f08 | fix-p0-security-permissions | ⬜ |
| [B-P0-05](spec.md#b-p0-05) | 🔴 P0 | request.ts 跳登录用 window.location 硬跳转，丢失 SPA 状态 | 0.3d | ✅ 已修复待验 | 0.3 | Trae | a963143 | fix-p0-frontend-layouts | ⬜ |
| B-P1-01 | 🟠 P1 | 登录表单未集成 Naive UI rules 校验，全手动 if 判断 | 0.5d | ✅ 已修复待验 | ~0.5d | Trae | 0cd7eaa | fix-p1-frontend-k1-login-author | ⬜ |
| B-P1-02 | 🟠 P1 | 文章详情页作者信息缺失（头像占位 + 不跳转） | 0.3d | ✅ 已修复待验 | ~0.3d | Trae | 0cd7eaa | fix-p1-frontend-k1-login-author | ⬜ |
| B-P1-03 | 🟠 P1 | 写文章未保存离开页面无提示，内容直接丢失 | 0.4d | ✅ 已修复待验 | ~0.4d | Trae | 0cd7eaa | fix-p1-frontend-k2-write-author-reload | ⬜ |
| B-P1-04 | 🟠 P1 | 关注页 userInfo 未加载处理缺失导致空串传参 | 0.2d | ✅ 已修复待验 | ~0.2d | Trae | 5320846 | fix-p1-frontend-k3-social | ⬜ |
| B-P1-05 | 🟠 P1 | 点赞/收藏乐观更新防并发不完善，计数可错乱负数 | 0.5d | ✅ 已修复待验 | ~0.5d | Trae | 5320846 | fix-p1-frontend-k3-social | ⬜ |
| B-P1-06 | 🟠 P1 | /messages 路由缺少登录态拦截（meta.requiresAuth） | 0.1d | ✅ 已修复待验 | ~0.1d | Trae | 63dbb94 | fix-p1-frontend-messages-auth | ⬜ |
| B-P1-07 | 🟠 P1 | 监控页 WebSocket 连接 URL 未携带 Token 鉴权 | 0.3d | ✅ 已修复待验 | ~0.3d | Trae | 5320846 | fix-p1-frontend-k3-social | ⬜ |
| B-P1-08 | 🟠 P1 | 作者主页/详情页参数 id 变化时页面不重新加载 | 0.3d | ✅ 已修复待验 | ~0.3d | Trae | 0cd7eaa | fix-p1-frontend-k2-write-author-reload | ⬜ |
| B-P2-01 | 🟡 P2 | 作者主页关注状态 followed 恒为 false，刷新丢失 | 0.3d | ✅ 已修复待验 | 0.3d | Trae | c72d43c | fix-p2-frontend-author-ux-swallow | ⬜ |
| B-P2-02 | 🟡 P2 | 密码修改成功后未通知后端 logout，旧 Token 仍可被利用 | 0.2d | ✅ 已修复待验 | 0.3d | Trae | c72d43c | fix-p2-frontend-auth-consistency | ⬜ |
| B-P2-03 | 🟡 P2 | 评论删除后未同步更新文章详情页评论计数 | 0.2d | ✅ 已修复待验 | 0.2d | Trae | c72d43c | fix-p2-frontend-auth-consistency | ⬜ |
| B-P2-04 | 🟡 P2 | 草稿/文章删除操作缺少二次确认提示 | 0.2d | ✅ 已修复待验 | 0.2d | Claude | 64f8f2c | fix-p2-frontend-bp2-quick-close | ⬜ |
| B-P2-05 | 🟡 P2 | 监控页告警 Tab 切换未自动触发加载 | 0.1d | ✅ 已修复待验 | 0.1d | Claude | 64f8f2c | fix-p2-frontend-bp2-quick-close | ⬜ |
| B-P2-06 | 🟡 P2 | 搜索页空关键字展示"未找到文章"误导用户 | 0.1d | ✅ 已修复待验 | 0.1d | Claude | 64f8f2c | fix-p2-frontend-bp2-quick-close | ⬜ |
| B-P2-07 | 🟡 P2 | uploadImage 未限制文件大小（5MB）和类型 | 0.3d | ✅ 已修复待验 | 0.3d | Trae | c72d43c | fix-p2-frontend-author-ux-swallow | ⬜ |
| B-P2-08 | 🟡 P2 | 批量 API .catch(() => {}) 静默吞异常，问题排查困难 | 0.5d | ✅ 已修复待验 | 0.5d | Trae | c72d43c | fix-p2-frontend-author-ux-swallow | ⬜ |
| B-P2-09 | 🟡 P2 | 登录态判断依赖两处数据源（Pinia vs localStorage）不一致 | 0.3d | ✅ 已修复待验 | 0.3d | Trae | c72d43c | fix-p2-frontend-auth-consistency | ⬜ |
| B-P2-10 | 🟡 P2 | 登出后整页刷新 window.location.href = '/' 过于粗暴 | 0.3d | ✅ 已修复待验 | 0.2d | Claude | 64f8f2c | fix-p2-frontend-bp2-quick-close | ⬜ |
| B-P2-11 | 🟡 P2 | 消息未读数仅路由变化刷新，新消息到达无实时更新 | 0.5d | ✅ 已修复待验 | 0.5d | Claude | b64c33e | fix-p2-frontend-notification-realtime | ⬜ |
| B-P2-12 | 🟡 P2 | 首页/搜索页无限滚动触发过于频繁，快速滚动并发请求 | 0.2d | ✅ 已修复待验 | 0.1d | Claude | 64f8f2c | fix-p2-frontend-bp2-quick-close | ⬜ |
| B-P2-13 | 🟡 P2 | useWebSocket 鉴权失败后无限重连无上限 | 0.2d | ✅ 已修复待验 | 0.2d | Claude | 64f8f2c | fix-p2-frontend-bp2-quick-close | ⬜ |
| B-P2-14 | 🟡 P2 | Markdown 渲染缺少 XSS 防护（DOMPurify/sanitize 未确认） | 0.3d | ✅ 已修复待验 | 0.1d | Claude | b64c33e | fix-p2-frontend-notification-realtime | ⬜ |
| B-P2-15 | 🟡 P2 | 分页参数 page/size 边界校验缺失，用户可传负值 | 0.2d | ✅ 已修复待验 | 0.2d | Claude | 64f8f2c | fix-p2-frontend-bp2-quick-close | ⬜ |
| **小计** | | **27 项（含B-P1）** | **8.4d** | | | | | | **0/27** |

---

## Part C: 后端链路完善类（25 项）

| 编号 | 优先级 | 问题标题（点击跳转） | 预计工时 | 状态 | 实际工时 | 认领人 | 关联 PR / Commit | 解决版本 | 验收通过 |
|------|--------|---------------------|----------|------|----------|--------|------------------|----------|----------|
| [C-P0-01](spec.md#c-p0-01) | 🔴 P0 | Auth 服务直连 System 库跨库 JOIN，破坏专库专用原则 | 2d | ✅ 已修复待验 | ~2d | Trae | 0e5af88 | fix-p0-auth-decouple-system | ⬜ |
| [C-P0-02](spec.md#c-p0-02) | 🔴 P0 | 缓存一致性严重缺失（权限 + 文章列表），变更后 30 分钟不一致 | 1d | ✅ 已修复待验 | 1.2 | Trae | f92de0a | fix-p0-cache-dubbo | ⬜ |
| [C-P0-03](spec.md#c-p0-03) | 🔴 P0 | Dubbo 调用 4 处无兜底，RPC 失败中断主流程 + notifyFollowed RuntimeException 过宽 | 0.5d | ✅ 已修复待验 | 0.5 | Trae | f92de0a | fix-p0-cache-dubbo | ⬜ |
| C-P0-04 | 🔴 P0 | 管理接口缺少权限注解（Role/Menu/kickout）存在越权漏洞 | 0.5d | ✅ 已修复待验 | 0.5 | Trae | 5d95f08 | fix-p0-security-permissions | ⬜ |
| C-P1-01 | 🟠 P1 | Follow 列表分页 N+1 查询（每页 10 条产生 20 条 COUNT SQL） | 0.5d | ✅ 已修复待验 | ~0.5d | Trae | 5b24027 | fix-p1-backend-follow-nplusone | ⬜ |
| C-P1-02 | 🟠 P1 | 网关 TraceId/Path/Log 过滤器非全局，新路由易遗漏 | 0.5d | ✅ 已修复待验 | ~0.5d | Trae | fab0be6 | fix-p1-backend-gateway-globalfilter | ⬜ |
| C-P1-03 | 🟠 P1 | 缺少 Refresh Token 刷新端点，登录生成 refreshToken 但无消费 | 1d | ✅ 已修复待验 | 1.1 | Trae | ae4c9b6 | fix-p1-backend-refresh-token | ⬜ |
| C-P1-04 | 🟠 P1 | Redis 操作 5 处无异常捕获，缓存故障导致雪崩 500 | 1d | ✅ 已修复待验 | 1.0 | Trae | 12f4ae0 | fix-p1-backend-redis-operator | ⬜ |
| C-P1-05 | 🟠 P1 | MenuController.myMenus 绕过 Sa-Token，直接信任 X-Login-Id Header | 0.2d | ✅ 已修复待验 | 0.2 | Trae | 930feb6 | fix-p1-backend-d67-baseline | ⬜ |
| C-P1-06 | 🟠 P1 | 全局异常处理器缺少 6 类关键异常（Rpc/DupKey/404/405 等） | 0.5d | ✅ 已修复待验 | 0.5 | Trae | 930feb6 | fix-p1-backend-d67-baseline | ⬜ |
| C-P2-01 | 🟡 P2 | 网关白名单路径与下游 Controller 映射不匹配（3 处 404） | 0.5d | ✅ 已修复待验 | 0.5d | Trae | 4620c4f | fix-p2-backend-gateway-onlineuser | ⬜ |
| C-P2-02 | 🟡 P2 | SaAuthWebFilter 白名单携带过期 Token 误拦截，无法重新登录 | 0.3d | ✅ 已修复待验 | 0.3d | Trae | 4620c4f | fix-p2-backend-gateway-onlineuser | ⬜ |
| C-P2-03 | 🟡 P2 | 所有 Dubbo Service/Reference 缺少 version 版本管理 | 0.3d | ✅ 已修复待验 | 0.3d | Trae | a673aa2 | fix-p2-backend-dubbo-uniform-version | ⬜ |
| C-P2-04 | 🟡 P2 | 登录风控（auth 服务）与解锁（system 服务）Redis 数据不互通 | 0.5d | ✅ 已修复待验 | 0.4d | Claude | f65dbed | fix-p2-backend-cp2-heavy | ⬜ |
| C-P2-05 | 🟡 P2 | 网关缺少限流/熔断/全局超时/请求体大小限制配置 | 0.5d | ✅ 已修复待验 | 0.5d | Claude | f65dbed | fix-p2-backend-cp2-heavy | ⬜ |
| C-P2-06 | 🟡 P2 | MongoDB 未配置时抛 CONTENT_NOT_FOUND(404) 错误码误导运维 | 0.2d | ✅ 已修复待验 | 0.2d | Claude | 26eb464 | fix-p2-backend-cp2-quick-close | ⬜ |
| C-P2-07 | 🟡 P2 | 在线用户数遍历全量 Token，1 万在线需 3-5 秒后台首页 | 0.3d | ✅ 已修复待验 | 0.3d | Trae | 4620c4f | fix-p2-backend-gateway-onlineuser | ⬜ |
| C-P2-08 | 🟡 P2 | 专栏接口缺失但网关白名单已放行（ColumnsController 不存在） | 0.2d | ✅ 已修复待验 | 0.2d | Claude | 26eb464 | fix-p2-backend-cp2-quick-close | ⬜ |
| C-P2-09 | 🟡 P2 | 枚举元数据接口缺登录校验，公开统计信息边界未定义 | 0.2d | ✅ 已修复待验 | 0.2d | Claude | 26eb464 | fix-p2-backend-cp2-quick-close | ⬜ |
| C-P2-10 | 🟡 P2 | Auth 服务缺少枚举元数据接口，前端登录页枚举来源不统一 | 0.3d | ✅ 已修复待验 | 0.3d | Claude | 26eb464 | fix-p2-backend-cp2-quick-close | ⬜ |
| C-P2-11 | 🟡 P2 | UserController.uploadAvatar 与 FileController 上传逻辑职责重叠 | 0.3d | ✅ 已修复待验 | 0.1d | Claude | 26eb464 | fix-p2-backend-cp2-quick-close | ⬜ |
| C-P2-12 | 🟡 P2 | Refresh Token 白名单 JTI 黑名单（登出后旧 RT 换新 AT 风险核查） | 0.3d | ✅ 已修复待验 | 0.1d | Claude | f65dbed | fix-p2-backend-cp2-heavy | ⬜ |
| C-P2-13 | 🟡 P2 | 详情页点赞/评论/收藏 后端 N+1 核查（C-P1-01 只修了 Follow） | 0.2d | ✅ 已修复待验 | 0.1d | Claude | 26eb464 | fix-p2-backend-cp2-quick-close | ⬜ |
| **小计** | | **21 项（含补充）** | **10.3d** | | | | | | **0/21** |

---

## 📊 汇总统计看板（每日自动算）

| 维度 | P0  | P1 | P2 | 总计 |
|------|-----|----|----|------|
| **待处理** ⏳ | 0 | 0 | 0 | **0** |
| **处理中** 🔄 | 0 | 0 | 0 | **0** |
| **阻塞中** ⏸️ | 0 | 0 | 0 | **0** |
| **已修复待验** ✅ | 13 | 20 | 33 | **66** |
| **验证通过** 🧪 | 0 | 0 | 0 | **0** |
| **已关闭** ❌ | 0 | 0 | 0 | **0** |
| **关闭率** | 100% | 100% | 100% | **100%** |
| **预计总工时剩余** | 0d | 0d | 0d | **0d** |

---

## 🎯 本周冲刺目标（W+1 周）

> 每周一填写本周冲刺的问题清单，周五检查关闭率。

| 周次 | 日期 | 计划关闭问题 | 实际关闭 | 关闭率 |
|------|------|--------------|----------|--------|
| W+1 | 2026-08-11 ~ 08-15 | P0 全 13 项 + P1 前 8 项 | P0 13/13 + P1 20/20 + P2 33/33（66 项全闭环，Claude Code N→O→P 三波并行） | 100% |
| W+2 | 2026-08-18 ~ 08-22 | P1 全 27 项 + P2 前 10 项 | - | - |
| W+3 | 2026-08-25 ~ 08-29 | P2 收尾 + 回归测试 | - | - |

---

*文档路径：`openspec/specs/project-audit-issues/issues-checklist.md`*
*与 spec.md 配合使用：spec.md 查详细方案，checklist.md 跟每日进度。*
