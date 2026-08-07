## Context

纯注释/模板变更，不涉及架构改动。当前 3 个目标文件注释已基本满足要求（先前注释工作已覆盖），本变更以**校准核对**为主。约束见 `proposal.md`（Why / Non-goals）与 `todolist/05` §7.4.1 / 7.4.4 / 7.4.5。

前端环境变量注入链路（本变更注释需回答的"生效链路"）：

```
        vue-web-ui/.env(.production)              env.d.ts（类型声明，与模板对齐）
                 │ 构建时静态替换（非运行时读取）
                 v
        import.meta.env.VITE_XXX
                 │
                 ▼
        request.ts: baseURL = VITE_API_BASE_URL ?? ''
                 │
      ┌──────────┴───────────┐
      v                      v
 VITE_API_BASE_URL 为空   已配置真实网关
      │                      │
      v                      v
 dev：同源 /api ──> vite server.proxy ──> 网关 8080
      │                      （vite.config.ts）
      └── 生产构建无此代理，必须由 .env.production 注入网关地址
```

## Goals / Non-Goals

**Goals:**
- 每个目标注释回答「生效位置 + 消费方 + 链路」三要素，符合 §7.4.1 三段式
- `.env.example` 的 5 个变量与 `env.d.ts` 声明一一对齐，每个变量标注消费方
- 逐项对照 `todolist/09` 验收清单核对，产物可被 `pnpm typecheck` 与 `git check-ignore` 验证

**Non-Goals:**
- 不新增配置项、不改动构建/运行行为
- 不对已完善注释做无意义扩写（避免制造噪音，违反 §7.4.5）

## Decisions

- **D1 注释格式**：统一采用 `todolist/05` §7.4.1 三段式行尾注释 `用途｜生效：{消费方}｜链路：{路径}`；前端 `.env*` 变量采用 §7.4.4（标注注入到哪个 `import.meta.env`、被 `request.ts`/`vite.config.ts` 哪个配置点消费）。
  *替代方案*：仅写一句用途 —— 被规范 §7.4.5 禁止（新人无法追溯生效链路）。
- **D2 模板单一来源**：`.env.example` 作为环境变量模板唯一来源，`env.d.ts` 顶部 JSDoc 显式声明「与 `.env.example` 保持一致，新增变量两端同步」。
  *替代方案*：每个子应用各自维护模板 —— 本项目为单应用（`@sca/web`），无拆分必要。
- **D3 校准策略**：先逐项对照验收清单核对既有注释，缺者补、不实者改、已达标者不动；不复写已完善的注释。
  *替代方案*：全量重写 —— 浪费且有噪音，且与 `enrich-project-comments` 已覆盖内容重复。
- **D4 .gitignore 边界**：模板文件放入 `vue-web-ui/.env.example`，根 `.gitignore` 第 82-84 行已忽略 `.env`/`.env.local`/`.env.*.local`，`.env.example` 不被忽略（已验证 `git check-ignore` 返回非忽略），可安全提交。

## Risks / Trade-offs

- 现状注释已完成度较高，校准可能无实质性改动 → 如实记录"已达标"结论，不强行制造 diff；验收以核对清单为准，而非 diff 规模
- `.env.example` 当前为 untracked，若直接提交会携带真实凭据风险 → 模板内仅放占位空值，真实地址一律写入 `.env`（被忽略），提交前 `git diff` 复核无凭据
- 注释指向组件名可能过时（如 `@sca/api/auth` 预留）→ 注释中标注"预留/未启用"，避免误导读者以为已实现