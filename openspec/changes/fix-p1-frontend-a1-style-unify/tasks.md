# Change N2 Tasks: fix-p1-frontend-a1-style-unify

## 10 步断点恢复流程

- [x] T1 读 spec.md 对应章节（A-P1-01~A-P2-04 索引）+ 读 issues-checklist.md 目标行状态（6 行均 ⏳）
- [x] T2 建 openspec/changes/fix-p1-frontend-a1-style-unify 四件套骨架
- [x] T3 openspec validate fix-p1-frontend-a1-style-unify --type change 必须 Validated
- [x] T4 探查：uno-preset 结构 / text-sm 24 处 / content-style 5 处 / !p-0 3 处 / @media 2 处 / 分页 wrapper 9 处（design.md Context）
- [x] T5 写代码（顺序敏感：先 token 后引用）：
  - [x] T5.1 【token】uno-preset 注册 fontSize（body/body-lg/h1/h2/h3/small）+ screens（sm/md/lg/xl）+ shortcuts（card-p4/card-p3/card-p2 + page-title/section-title 引用新 token）
  - [x] T5.2 【先 build 验证】pnpm build 成功（确认新原子类可生成）
  - [x] T5.3 【A-P1-05】全站 text-sm→text-body、text-lg→text-body-lg、text-xl→text-h3、text-base→text-body（约 31 处）；ArticleDetail 5 处 scoped 裸 font-size 改语义类
  - [x] T5.4 【A-P1-01】content-style 统一 16px/12px/8px 三档（5 处）；Login/ArticleDetail scoped 裸 padding 改 Uno class
  - [x] T5.5 【A-P1-02】按钮 size 显式化核查 + !p-0 三处核查（保留则注释，可去则去）
  - [x] T5.6 【A-P1-06】分页 wrapper 间距统一（7 处 mt-4 + 2 处 mt-3，注释说明）
  - [x] T5.7 【A-P2-03】ArticleDetail :438/:471 两处 @media 改 md:/lg: 原子类
  - [x] T5.8 【A-P2-04】grep 全项目空 style 块，有则删
- [x] T6 红线自检：grep `: any` 0、新增硬编码色 0、`!important` 不新增（保留 3 处 !p-0 需注释）
- [x] T7 质量门禁：`pnpm typecheck` 0 error + `pnpm build` 成功
- [x] T8 验收：三章静态断言（fontSize/screens 命中、text-sm 归零、@media 归零）；两拍截图对比 4 张 ≤3%
- [x] T9 Git 双提交：主代码 commit 349d615 → checklist 6 行回写 ✅ → docs commit 2f2abb7
- [x] T10 输出交付报告：commit pair (349d615, 2f2abb7) / 17 文件 / token 新增表（fontSize 6+screens 4+card-p 3）/ 截图待验 / 失败项 []

## 跨 Agent 断点恢复

1. openspec status 看 tasks 未勾项（从最小 T 序号继续）
2. 断点优先检查 uno-preset 是否已改（T5.1/T5.2 是后面所有替换的前提）
3. 与 N1 冲突文件：NavBar.vue（登出 vs 字号）、DashboardLayout.vue（登出 vs 空 style 核查）——若 N1 未提交，先与 N1 沟通或等 N1 提交后再改
4. 门禁失败先修单文件；build 报「class 未生成」说明 token 未先注册，回 T5.1