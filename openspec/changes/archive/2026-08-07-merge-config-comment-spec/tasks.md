# Tasks: §7.4 并入根 CLAUDE.md

> 实施说明：本变更只做 05 任务的收尾动作——将已审阅定稿的 §7.4 规范并入根 CLAUDE.md，并更新 05 文档状态。内容以 `todolist/05-...md`「一」节为准，原样复制不改措辞。

## 1. §7.4 并入根 CLAUDE.md

- [x] 1.1 将根 `CLAUDE.md` §7 中 `### 7.3 Git 提交规范` 小节之后、`## 8. 全局红线` 之前，插入 `### 7.4 配置与占位符注释规范`（内容 = `todolist/05-配置注释规范与CLAUDE.md并入.md`「一」节全文，含引言 blockquote 与 7.4.1~7.4.5 子小节，原样复制）

## 2. 05 文档状态更新

- [x] 2.1 更新 `todolist/05-配置注释规范与CLAUDE.md并入.md` 文档级 blockquote 状态为「已并入根 CLAUDE.md（2026-08-07）」
- [x] 2.2 在 05 文档「一」节顶部标注「本节已并入根 CLAUDE.md §7.4，以 CLAUDE.md 为准」，并勾选验收清单中「并入」相关项

## 3. 验证

- [x] 3.1 `git diff --stat` 确认变更仅涉及 `CLAUDE.md` 与 `todolist/05-...md`
- [x] 3.2 人工核验根 `CLAUDE.md` §7.3 / §7.4 / §8 三级标题层级与 Markdown 结构完整
- [x] 3.3 `openspec validate --change merge-config-comment-spec` 通过