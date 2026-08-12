# Change P1 Tasks: fix-p1-frontend-a1-p2-longtail

## 10 步断点恢复流程

- [x] T1 读 spec.md 对应章节（A-P1-04/A-P2-01/02/05 索引）+ 读 issues-checklist.md 目标行状态（4 行 ⏳）
- [x] T2 建 openspec/changes/fix-p1-frontend-a1-p2-longtail 四件套骨架
- [x] T3 openspec validate fix-p1-frontend-a1-p2-longtail --type change 必须 Validated
- [x] T4 探查：ArticleMarkdown scoped 160 行 / z-20 ×1 / py-16 ×9 + py-24 ×1 / search-highlight global.css（design.md Context）
- [x] T5 写代码：
  - [x] T5.1 【token】uno-preset 注册 zIndex（modal/dropdown/nav/footer/default）+ colors 新增 search-highlight-bg/text + code-* 6 色
  - [x] T5.2 【A-P2-01】全站 z-20 定位并替换语义类（z-nav）
  - [x] T5.3 【A-P2-02】shortcuts 新增 empty-page/empty-card；10 处 n-empty py-16/py-24 替换
  - [x] T5.4 【A-P2-05】global.css .search-highlight 改 var(--color-search-highlight-*)
  - [x] T5.5 【A-P1-04】新建 markdown.scss（.md-body 前缀 + CSS var + [data-theme=dark] 预留）；ArticleMarkdown 删 scoped 硬编码改引入
  - [x] T5.6 【A-P1-04】hljs 代码块 6 色 token 化（等价取值，不改变视觉）
- [x] T6 红线自检：grep scoped 内 `#[0-9a-fA-F]` 0（ArticleMarkdown）、`z-[0-9]` 页面 0、py-16/py-24 0
- [x] T7 质量门禁：`pnpm typecheck` 0 error + `pnpm build` 成功
- [x] T8 验收：三章静态断言（grep 6 项）+ 两拍截图（详情页代码块 / 搜索高亮）
- [x] T9 Git 双提交：主代码 commit a07c118 → checklist 4 行回写 ✅ → docs commit 7b5535c
- [x] T10 输出交付报告：commit pair (a07c118, 7b5535c) / 21 文件（1 新建）/ token 新增表（zIndex 5+code 10+search 2+blank 2）/ 失败项 []

## 跨 Agent 断点恢复

1. openspec status 看 tasks 未勾项（从最小 T 序号继续）
2. **前置依赖：N2（fix-p1-frontend-a1-style-unify）必须先提交**（uno-preset 同文件 fontSize/screens 冲突），确认 git log 有 N2 提交后再动 uno-preset
3. T5.5 markdown.scss 路径先确认 packages/ui exports（D1 决策）
4. 门禁失败先修单文件，不强行提交