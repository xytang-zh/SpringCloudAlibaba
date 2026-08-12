# Change N2 Proposal: fix-p1-frontend-a1-style-unify

## 1. Why

本 Change 打包 6 条前端样式规范问题（A-P1-01/02/05/06 + A-P2-03/04），核心矛盾：**设计 Token 中枢（uno-preset）缺少 4 类语义键（fontSize/screens/zIndex/padding 语义），导致页面层三套写法并存**（Uno 原子类 / Naive content-style / scoped CSS 裸值），后续改主题/响应式需逐处手工替换。

| ID | 现状（探查证据） | 影响 |
|---|---|---|
| A-P1-01 | padding 三套并存：`content-style="16px"`（MyComments:51/Manage:86/Drafts:64/Follows:73/Monitor:438）、`px-4 py-6`（Home/Search/Messages/AuthorProfile）、scoped CSS 裸值（Login:345 `padding:40px`、ArticleDetail:314/466/473） | 卡片间距无规范，页面间视觉漂移 |
| A-P1-02 | 真实 `!important` 已 0 处（历史 9 处大部分已随 I 系列清理）；残留 3 处 UnoCSS important 变体 `!p-0`（NavBar:7/ArticleCard:156/Manage:92）；按钮显式传 `size` 与非显式混用 | 按钮形态不统一，important 变体掩盖优先级问题 |
| A-P1-05 | uno-preset designTokens 无 fontSize；`text-sm` 24 处 / 14 文件、`text-lg` 5 处、`text-xl` 1 处、`text-base` 1 处；另有 scoped CSS 裸 font-size（ArticleDetail:351 `1.9rem` 等 5 处） | 字号体系无 token，标题/正文/辅助文本混用 |
| A-P1-06 | 现状：内容列表 7 处分页 `justify-center`（Drafts/MyArticles/MyComments/Manage/Likes/Favorites/Follows）+ 管理页 2 处 `justify-end`（Monitor:489/OperationLog:127）——**恰符合规范** | 需核查确认 + 统一间距（mt-4 vs mt-3） |
| A-P2-03 | 仅 ArticleDetail.vue 两处 `@media (max-width: 1023px)`（:438）/ `(max-width: 767px)`（:471），其余页面已用 `md:`/`xl:` 前缀 | 断点无 token，硬编码 1023/767 与 Tailwind 标准 1024/768 不一致 |
| A-P2-04 | DashboardLayout.vue 已无 `<style>` 块（历史 76 行文件已删） | 需全项目 grep 兜底确认无其他空块 |

## 2. What Changes

### 2.1 uno-preset 补 3 类语义 Token（支撑 A-P1-01/05 + A-P2-03）
**文件：`vue-web-ui/packages/uno-preset/src/index.ts`**
- `fontSize`：`{ 'body': '14px', 'body-lg': '16px', 'h1': '32px', 'h2': '24px', 'h3': '20px', 'small': '12px' }`（UnoCSS `text-body`/`text-h1` 等原子类自动生成）
- `screens`：`{ sm: '640px', md: '768px', lg: '1024px', xl: '1280px' }`（Tailwind 标准，`lg:`/`md:` 前缀统一）
- `zIndex`：P1 阶段（A-P2-01）才注册，本 Change 不引入
- shortcuts 更新：`page-title` 用 `text-h2`、`section-title` 用 `text-h3`、新增 `card-p4` / `card-p3` / `card-p2` 语义（padding 通道）

### 2.2 A-P1-01 padding 语义化（代表性页面）
- 统一规则：列表/文章卡片 `p-4 (16px)`；内嵌子卡片 `p-3 (12px)`；后台表格卡 `p-2`；裸容器无内容 `p-0`
- 替换范围（代表性，不追求 100%）：Home/Search/Messages/AuthorProfile 的 `px-4 py-6` wrapper 保留（页面级间距）；统一 n-card `content-style` 为语义类 `card-p4`/`card-p3`；Login.vue:345 与 ArticleDetail.vue:314/466/473 的 scoped CSS 裸 padding 改为 Uno 类（若 scoped 必须保留则用 `var(--spacing-*)` 或登记值）

### 2.3 A-P1-02 按钮规范
- 全站检查 `<n-button>`：主操作显式 `size="medium"`（默认值，显式声明对齐语义）、表格行内操作 `size="small"`、导航图标按钮保持 `quaternary` 形态
- 3 处 `!p-0` 核查：NavBar:7（顶栏图标按钮覆盖 padding 合理，保留 + 注释）、ArticleCard:156 / Manage:92 若可通过非 important 方式达到（用 `:deep()` 或结构调整）则去掉 `!` 前缀

### 2.4 A-P1-05 字号替换
- 替换表：`text-sm` → `text-body`（14px 语义）、`text-lg` → `text-body-lg`（16px）、`text-xl`（NavBar:7 站名）→ `text-h3`、`text-base` → `text-body`；ArticleDetail scoped CSS 裸 font-size 5 处 → 对应 `text-*` 原子类或 CSS var
- 保留：hljs 代码块内部字号（A-P1-04 Markdown 另案）

### 2.5 A-P1-06 分页位置核查统一
- 现状已符合「内容列表居中 / 后台管理右对齐」，无结构性改动
- 统一间距：7 处居中 wrapper 统一 `mt-4 flex justify-center`；2 处右对齐统一 `mt-3 flex justify-end`（对齐现状，消除 mt-4/mt-3 混用）

### 2.6 A-P2-03 断点 token 化
- ArticleDetail.vue:438 `@media (max-width: 1023px)` → 拆为 `md:hidden` / `lg:flex` 等原子类（或 `@media (max-width: 1023px)` 改 1024 对齐标准断点）；:471 `(max-width: 767px)` → `md:` 前缀原子类
- uno-preset `screens` 注册后，`lg:`/`md:` 前缀立即生效（无需 other 配置）

### 2.7 A-P2-04 空 style 块兜底
- `grep -rn "<style" vue-web-ui/src --include="*.vue"` 全量核查，凡是空的 `<style scoped></style>`（无内容）一律删除；DashboardLayout 已无，预期 0 处待删（若有则删）

## 3. Capabilities

- 字号体系 token 化：改主题字号一处生效，24+ 处硬编码消失
- 断点 token 化：1023/767 硬编码消失，响应式断点统一 1024/768
- padding 语义通道：卡片间距 4 档规范落地
- 全站按钮 size 显式化
- 空 style 块清零

## 4. Impact / 兼容性

- uno-preset 是 Change I 既有交付物，扩展键不破坏既有 shortcuts/rules
- fontSize/screens 注册后，`text-body` 等新原子类才会被 UnoCSS 扫描生成——**必须先改 preset 再改页面**（顺序敏感，防止 build 期 class 不存在）
- 视觉等价替换：字号 14px 语义 ≈ 原 text-sm（Tailwind 默认 14px），16px ≈ text-lg（默认 18px→16px 有 2px 收窄，属统一规范，可接受），截图基线会微变但无色差

## 5. Non-Goals

1. ❌ 不引入 zIndex token（A-P2-01 单独 P1 阶段）
2. ❌ 不重建 EmptyState 组件（A-P2-02 单独 P1 阶段）
3. ❌ 不引入 Markdown 主题（A-P1-04 单独 P1 阶段）
4. ❌ 不追求全站 100% padding 替换（本轮覆盖代表性页面，剩余在 P1 阶段随 A-P2-02 一并收）
5. ❌ 不改任何后端 / 前端逻辑代码（纯样式层）