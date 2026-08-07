# Markdown 编辑器选型与个人主页实现调研说明

> 调研日期：2026-08-07
> 数据来源：GitHub API（实时抓取 star 数 / 最近更新时间）、各项目官方文档、本项目现状代码
> 关联文档：[个人博客项目需求文档.md](./个人博客项目需求文档.md)（技术栈表格中已规划 `commonmark-java` 后端渲染 + `v-md-editor` 前端编辑器，本文档在此基础上做验证与修正）

---

## 一、调研背景与需求拆解

### 1.1 你的核心诉求

| # | 诉求 | 关键点 |
|---|------|--------|
| 1 | 新建文章时引入 Markdown 编辑器，并支持**预览** | 编辑器要有「编辑 / 预览」能力，最好有传统分屏预览 |
| 2 | 发布后，读者浏览时就是预览的样子 | **编辑器预览的渲染结果 = 详情页渲染结果**（渲染一致性） |
| 3 | 详情页目录像 Typora 一样**可展开 / 收起大纲**（目录层级） | 目录需要树形折叠，而非只读的平铺列表 |
| 4 | 了解成熟博客 / 论坛的**个人主页**页面与逻辑如何实现 | 为本项目用户中心 / 作者主页提供参考 |

### 1.2 本项目现状（已核对代码）

| 模块 | 现状 | 与需求的差距 |
|------|------|-------------|
| `views/dashboard/Write.vue` | 正文是 **`<n-input type="textarea">` 纯文本框** | ❌ **尚未接入任何 Markdown 编辑器**，预览、工具栏、图片上传全无 |
| `components/ArticleMarkdown.vue` | 已用 **markdown-it + highlight.js + DOMPurify** 渲染，并提取标题目录 | ✅ 渲染链路已通（前端渲染），可复用 |
| `components/TocNav.vue` | 目录导航：h2 编号、h3 缩进、点击平滑滚动、`useArticleToc` 滚动高亮 | ⚠️ 目录是**平铺只读**，**不支持大纲折叠**，且只处理 h2/h3 两级 |
| `views/ArticleDetail.vue` | 详情页已有「右侧目录 + 窄屏收起」 | ⚠️ 侧栏收起 ≠ 大纲折叠；渲染走前端 markdown-it |
| 后端 `spring-cloud-article` | 文章存 `content_md`（Markdown 原文），**commonmark-java 渲染尚未实现** | ⚠️ 需求文档规划的后端渲染未落地；当前渲染实际在前端 |
| `views/dashboard/Profile.vue` | 个人资料卡 + 关注/粉丝/文章/专栏统计 + 最近文章列表 | ⚠️ 无「他人视角」、无关注/粉丝列表页、无 tab 化内容分区 |

> **结论**：本项目最核心的缺口是 **①Write 页接入编辑器（含预览）** 和 **②详情页目录折叠**；渲染链路（前端 markdown-it）与个人主页雏形已存在。

---

## 二、成熟博客 / 论坛项目盘点（GitHub 实时数据）

> 以下 star / 更新时间均为 2026-08-07 通过 GitHub API 抓取。这些项目在国内 Gitee 均有镜像或官方同步。

### 2.1 博客系统

| 项目 | Star | 语言 | 类型 | 说明 |
|------|-----:|------|------|------|
| [Halo](https://github.com/halo-dev/halo) | 39,481 | Java | 建站 / 博客 | 国内最活跃的 Java 建站系统，主题插件生态成熟，文章支持 Markdown 与富文本双编辑器 |
| [Hexo](https://github.com/hexojs/hexo) | 41,768 | TypeScript | 静态博客框架 | 静态生成，markdown 源文件驱动，个人博客最常见 |
| [Typecho](https://github.com/typecho/typecho) | 12,418 | PHP | 动态博客 | 轻量，Markdown + 插件扩展 |
| [蘑菇博客 mogu_blog_v2](https://github.com/moxi624/mogu_blog_v2) | 1,811 | Java | 博客（微服务） | 与 Spring Cloud 微服务架构最接近的参考，前后端分离 |
| [Solo](https://github.com/88250/solo) | 1,743 | Java | 博客 | B3log 社区博客端，同作者为 Vditor |
| [VitePress](https://github.com/vuejs/vitepress) | 18,138 | Vue | 文档站 | 大纲/目录体验优秀，可参考其目录组件交互 |

### 2.2 论坛 / 社区（贴吧类）

| 项目 | Star | 语言 | 类型 | 说明 |
|------|-----:|------|------|------|
| [Discourse](https://github.com/discourse/discourse) | 47,611 | Ruby | 社区论坛 | 体验最重的现代论坛，用户页功能最全 |
| [NodeBB](https://github.com/NodeBB/NodeBB) | 15,180 | Node.js | 社区论坛 | 现代 SPA 论坛，用户主页 tab 丰富 |
| [Flarum](https://github.com/flarum/framework) | 6,739 | PHP | 轻量论坛 | 简洁论坛，用户页精致 |
| [Symphony](https://github.com/88250/symphony) | 2,938 | Java | 论坛/问答/BBS/博客 | B3log 社区平台，Java 生态参考 |

---

## 三、个人主页（用户主页）页面结构与实现逻辑

### 3.1 通用页面结构（成熟项目高度趋同）

```
┌────────────────────────────────────────────────────────┐
│ ① 信息区 ProfileHeader                                   │
│    头像 | 昵称 / @用户名 | 简介 bio | 徽章/认证 | 关注按钮│
│    统计条：文章数 · 阅读量 · 获赞 · 粉丝 · 关注           │
├──────────────────────┬─────────────────────────────────┤
│ ② 内容标签页 Tabs      │                                │
│   · 文章 / 帖子        │   ③ 内容流（分页 / 无限滚动）    │
│   · 评论 / 回复        │     卡片式列表：标题、封面、摘要、│
│   · 收藏               │     时间、互动数                │
│   · 点赞               │                                │
│   · 关注的人 / 粉丝    │                                │
│   · 草稿（仅本人）      │                                │
└──────────────────────┴─────────────────────────────────┘
```

- **路由**： `/user/{id}`（本项目已有 `/articles/:id`，需补充用户公开主页路由）
- **权限区分**：`isSelf = viewer.id === profile.id`
  - 本人视角：可「编辑资料」、可见「草稿 / 私密」、可见「数据统计」
  - 他人视角：只读公开内容 + 「关注 / 私信」按钮

### 3.2 代表项目实现要点

| 项目 | 用户主页实现 | 可借鉴点 |
|------|-------------|---------|
| **NodeBB** | `/user/{userslug}`，tabs：Profile / Posts / Best / Topics / Followers / Following / Votes；顶部统计小部件（joined、reputation、post count、profile views） | tab 化内容分区 + 统计条 |
| **Discourse** | 用户页 tabs：Activity（posts/topics/replies/likes/solved）、Summary、Notifications；基于 **user actions stream** 统一事件流 | 用「用户行为流」统一驱动各 tab，避免每 tab 单独设计 |
| **Flarum** | `/u/{username}`，用户卡片 + posts/discussions 列表 + badges、groups | 简洁卡片 + 徽章 |
| **Halo** | 作者主页 = 文章列表 + 归档 + 标签 + 分类（主题驱动） | 归档 / 标签导航 |
| **本项目 Profile.vue** | 资料卡 + 关注/粉丝/文章/专栏统计 + 最近文章 | 已有雏形，见 §3.5 |

### 3.3 后端数据模型与 API 设计（可供本项目落地）

**数据表**（本项目的 `t_user` 已含 profile 字段；需补充互动表）：

| 表 | 关键字段 | 说明 |
|----|----------|------|
| `t_follow` | `follower_id`、`following_id`、`status`、`create_time` | 关注关系；`(follower_id, following_id)` 唯一约束防重复 |
| `t_article` | `author_id`、`status`（1 草稿 / 3 发布）、`publish_time`、`view_count`、`like_count` | 已有 |
| `t_like` / `t_favorite` | `user_id`、`target_id`、`type`、`create_time` | 点赞 / 收藏 |
| `t_user` | 冗余统计字段：`follower_count`、`following_count`、`article_count`、`like_received_count` | 计数冗余到用户表，读快写慢 |

**统计计数策略**（成熟项目通用）：
- 写入时：Redis 计数器（`INCR`）累积 → **XXL-JOB 定时批量回写** DB（本项目已规划 XXL-JOB）
- 读取时：先 Redis 后 DB，避免每次 COUNT 全表
- 阅读量：`view_count` 延迟写 + 批刷

**RESTful API**（对齐本项目 `/api/{服务名}` 契约）：

```
GET  /api/system/users/{id}                 # 公开个人主页资料（含统计）
GET  /api/system/users/{id}/articles        # 该用户已发布文章（分页）
GET  /api/system/users/{id}/followers       # 粉丝列表（分页）
GET  /api/system/users/{id}/followings      # 关注列表（分页）
GET  /api/system/users/{id}/likes           # 获赞过的文章（分页）
GET  /api/system/users/{id}/favorites       # 收藏列表（分页）
POST /api/system/users/{id}/follow          # 关注 / 取消关注（幂等）
GET  /api/system/users/{id}/…/stats         # 可选：独立统计接口
```

### 3.4 前端实现

- 组件拆分：`ProfileHeader.vue`（信息 + 统计条）+ `ProfileTabs.vue`（`n-tabs`）+ `ArticleListCard.vue`（列表卡片，复用首页文章卡片样式，保持风格统一）
- 分页：`usePagination` 组合式函数 + 分页器或 `@vueuse/core` 的 `useInfiniteScroll` 无限滚动
- 权限：Pinia `useUserStore` 判断 `isSelf`，控制「编辑资料」入口与「草稿」tab
- 路由：`/user/:id` 加入路由表，懒加载
- 统计：`stats` 与 `profile` 并行请求（参考现有 `Profile.vue` 的 `Promise.all` 写法）

### 3.5 对本项目 Profile.vue 的差距分析

| 现有 | 缺失 / 建议 |
|------|------------|
| 资料卡 + 关注/粉丝/文章/专栏统计 | 增加**他人视角**路由 `/user/:id`（当前仅本人 `/dashboard/profile`） |
| 最近文章列表（1 页 5 条） | 改为**分页 tab 化**：文章 / 评论 / 收藏 / 点赞 / 关注 / 粉丝 |
| dashboard 下已有 MyArticles/Drafts/Likes/Favorites/Follows/Stats 等页面 | 可复用其列表逻辑，抽成共享组件，页面间风格统一 |

---

## 四、Markdown 编辑器选型调研

### 4.1 需求拆解（三个硬指标）

1. **编辑器 + 预览**：新建/编辑时所见内容可预览
2. **发表即预览**：详情页渲染结果与编辑器预览一致（渲染一致性）
3. **Typora 式目录大纲**：详情页目录可展开/收起（树形折叠）

### 4.2 候选方案对比（GitHub 实时数据）

| 编辑器 | Star | 框架 | 编辑模式 | 预览=发布渲染 | 目录大纲 | Vue3 集成 | 维护状态 |
|--------|-----:|------|----------|--------------|----------|-----------|----------|
| **[Vditor](https://github.com/Vanessa219/vditor)** | 11,205 | 原生 TS（框架无关） | 所见即所得 / **即时渲染（类 Typora）** / 分屏预览 | ✅ `Vditor.preview()` 与编辑器同用 **Lute** 渲染 | ✅ **原生 outline 折叠**（已核实源码带折叠箭头） | 需手动封装 wrapper | 活跃（2026-07） |
| **[md-editor-v3](https://github.com/imzbf/md-editor-v3)** | 2,570 | Vue3 + TS | 分屏预览（编辑/预览同屏） | ✅ `<MdPreview>` 与 `<MdEditor>` **同渲染引擎** | ⚠️ `<MdCatalog>` 目录树，**无原生折叠箭头**（可 `showLevel` 限深 / 自定义） | ✅ **原生 Vue3 组件** | 活跃（2026-08-06） |
| [Milkdown](https://github.com/Milkdown/milkdown) | 11,785 | TS / ProseMirror | 所见即所得 | 需自建渲染 | 需自建 | 有 Vue 版但集成重 | 活跃 |
| [tui.editor](https://github.com/nhn/tui.editor) | 18,012 | TS | 所见即所得 + 分屏 | ✅ | ❌ | React 为主 | **停止维护**（2024-08 后无更新） |
| [ByteMD](https://github.com/pd4d10/bytemd) | 1,363 | TS | 分屏预览 | ✅ | ❌ | React 为主 | 低维护 |
| 自研（markdown-it，本项目现状） | 21,786（markdown-it） | TS | 无编辑器（textarea） | ✅（ArticleMarkdown 已实现） | ⚠️ TocNav 无折叠 | ✅ | MIT 稳定 |

### 4.3 关键能力验证（已核对源码）

**① Vditor 大纲折叠 —— 原生支持 ✅**
- 源码 `src/ts/markdown/outlineRender.ts`：对含子标题的节点插入 `vditor-outline__action` 折叠箭头图标，并绑定 click 切换展开/收起。
- 即 Vditor 的侧边大纲就是 Typora 式可折叠目录，**开箱即用**。

**② md-editor-v3 预览组件 —— 原生支持 ✅**
- README 明确提供 `<MdPreview :modelValue="text">`（纯预览，无编辑器、无事件监听）与 `<MdCatalog :editorId="id" :scrollElement="scrollElement">`。
- 与 `<MdEditor>` 共用同一套渲染逻辑与主题（github / vuepress / cyanosis 等），**天然保证「发表即预览」一致**。
- 目录为递归树（`TocItem.children`），支持 `showLevel` 控制层级，但**无默认折叠箭头**。

**③ 渲染一致性是本需求的核心**
- 编辑器预览与详情页渲染**必须共用同一渲染引擎**，否则「预览是 A、发布是 B」。
- 推荐路径：写作用 `<MdEditor>`，详情页用 `<MdPreview>`（同为 md-editor-v3 引擎）→ 天然一致。
- 若后端再用 `commonmark-java` 渲染另一份 HTML，则会出现**两套渲染结果**，需明确主次（见 §5.2）。

### 4.4 推荐结论

> **主推荐：md-editor-v3**（与本项目 Vue3 + TS + Naive UI 技术栈 100% 契合）
>
> **备选：Vditor**（若「Typora 式三模式编辑 + 大纲折叠开箱即用」是强需求）

| 维度 | md-editor-v3（主推） | Vditor（备选） |
|------|----------------------|----------------|
| Vue3 集成 | ✅ 原生组件，零封装 | ⚠️ 需手动初始化 + 封装 wrapper |
| 发表即预览 | ✅ MdEditor 与 MdPreview 同引擎 | ✅ preview() 与编辑同 Lute 引擎 |
| 大纲折叠 | ⚠️ 需在 TocNav 上自研折叠，或 MdCatalog 限深 | ✅ 原生折叠箭头 |
| 中文文档 | ✅ 完善 | ✅ 完善 |
| 与现有代码衔接 | 与现有 markdown-it 同源，ArticleMarkdown 平滑迁移 | 渲染引擎换成 Lute，与现有 markdown-it 两套 |

---

## 五、推荐落地方案

### 5.1 技术选型（推荐）

```
前端（vue-web-ui）
├── 编辑器：md-editor-v3  <MdEditor>           → Write.vue 替换 textarea
├── 详情渲染：md-editor-v3 <MdPreview>          → 替换/增强 ArticleMarkdown（或保留 markdown-it 渲染 + MdPreview 换肤对齐）
├── 目录大纲：增强现有 TocNav.vue 支持树形折叠（自研，可控、风格统一）
│   └─ 备选：md-editor-v3 <MdCatalog>（showLevel 限深）或 Vditor outline
后端（spring-cloud-article）
├── 主渲染：前端完成（存 Markdown 原文，读取时前端渲染）
├── commonmark-java：仅作 SEO 静态快照 / ES 纯文本 / RSS / 无 JS 兜底（可选）
└── 上一篇已规划的 content_md 存储不变
```

### 5.2 渲染位置决策（建议前端为主）

| 方案 | 说明 | 优劣 |
|------|------|------|
| **A. 前端渲染为主（推荐）** | 存 `content_md`，编辑器预览与详情页都用 md-editor-v3 渲染 | ✅ 预览=发布，改造最小（复用现有前端渲染思路）；⚠️ SEO 弱（可另做 SSR/静态快照） |
| B. 后端渲染为主 | commonmark-java 渲染 HTML 入库，前端仅展示 | ✅ SEO 好；⚠️ 与编辑器预览可能不一致（两套渲染引擎、扩展语法/锚点 id 细节难对齐） |
| C. 前后端双轨 | 前端渲染为主，后端 commonmark 仅用于 ES 纯文本 / RSS / 快照 | ✅ 兼顾；⚠️ 需明确定位，避免两套渲染结果冲突 |

### 5.3 大纲折叠实现（Typora 式）

在现有 `TocNav.vue` 上增强（推荐，风格可控、与 Naive UI 统一）：
1. `ArticleMarkdown` 提取目录时改为**树形结构**（`{ level, text, id, children[] }`，支持 h2→h3→h4 多级）
2. `TocNav.vue` 递归渲染，每个含子级的节点加 `n-collapse` / 折叠箭头 + 展开状态
3. 保留 `useArticleToc` 滚动高亮，点击滚动 `scrollIntoView`
4. 窄屏：整栏收起（现有逻辑）+ 大纲节点折叠（新增）两级收起

> 备选：直接用 md-editor-v3 `<MdCatalog>`（自带高亮/滚动/点击跳转，但需自定义折叠样式），或 Vditor outline（原生折叠，但需引入 Vditor 渲染链路）。

### 5.4 落地步骤（对接现有代码）

1. **Write.vue**：安装 `md-editor-v3`，用 `<MdEditor v-model="form.contentMd">` 替换 textarea；标题/摘要/专栏保持不变；图片上传可接 MinIO 上传组件（需求文档 §3.7 已规划）
2. **ArticleDetail.vue**：渲染改用 `<MdPreview :modelValue="article.contentMd">`（或保留 ArticleMarkdown 但换用同一主题），保证与编辑器预览一致
3. **TocNav.vue**：目录改树形 + 折叠（§5.3）
4. **后端**：确认 `content_md` 存储不变；commonmark-java 若确需，仅用于 ES 纯文本 / RSS / 快照（§5.2 决策后定）
5. **个人主页**：新增 `/user/:id` 公开主页路由 + 关注/粉丝/收藏/点赞 tab（§3），复用 dashboard 现有页面组件

---

## 六、待确认事项（决策点）

| # | 事项 | 选项 | 我的倾向 |
|---|------|------|----------|
| 1 | **编辑器主选** | A. md-editor-v3（Vue3 原生）｜ B. Vditor（三模式+原生折叠） | **A**（技术栈契合），若强需 Typora 三模式编辑则 B |
| 2 | **渲染位置** | A. 前端为主｜ B. 后端 commonmark 为主｜ C. 双轨 | **A**，commonmark 仅作 SEO/ES 补充 |
| 3 | **大纲折叠实现** | A. 增强现有 TocNav+ArticleMarkdown｜ B. 用 MdCatalog｜ C. 用 Vditor outline | **A**（风格可控、复用现有） |
| 4 | **个人主页范围** | A. 仅本人 dashboard（现状）｜ B. 增加他人视角 `/user/:id` + 关注/粉丝列表 | **B**（对齐成熟项目），工作量中等 |
| 5 | **编辑器默认模式** | 分屏预览 / 所见即所得 / 即时渲染 | 视 #1 选型而定 |

> 请对以上 5 个决策点给出确认或调整，我再据实完善最终方案并（如需）进入实施。

---

## 七、参考资料

> 所有 GitHub 数据抓取于 2026-08-07；链接均为编程相关官方仓库 / 文档。

**博客 / 论坛项目**
- [Halo](https://github.com/halo-dev/halo) ｜ [Hexo](https://github.com/hexojs/hexo) ｜ [Typecho](https://github.com/typecho/typecho) ｜ [蘑菇博客](https://github.com/moxi624/mogu_blog_v2) ｜ [Solo](https://github.com/88250/solo) ｜ [Symphony](https://github.com/88250/symphony)
- [Discourse](https://github.com/discourse/discourse) ｜ [NodeBB](https://github.com/NodeBB/NodeBB) ｜ [Flarum](https://github.com/flarum/framework)

**Markdown 编辑器**
- [Vditor](https://github.com/Vanessa219/vditor)（作者 B3log，官方文档 https://b3log.org/vditor）
- [md-editor-v3](https://github.com/imzbf/md-editor-v3)（官方文档 https://imzbf.github.io/md-editor-v3）
- [Milkdown](https://github.com/Milkdown/milkdown) ｜ [ByteMD](https://github.com/pd4d10/bytemd) ｜ [tui.editor](https://github.com/nhn/tui.editor)

**渲染 / 安全**
- [markdown-it](https://github.com/markdown-it/markdown-it) ｜ [highlight.js](https://github.com/highlightjs/highlight.js) ｜ [DOMPurify](https://github.com/cure53/DOMPurify)
- 后端 `commonmark-java`：https://github.com/commonmark/commonmark-java