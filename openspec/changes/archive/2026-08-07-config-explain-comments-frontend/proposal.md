## Why

本项目是学习向项目，核心读者是学习者。前端构建与运行配置（`vite.config.ts`、`request.ts` 的 `import.meta.env` 消费、`env.d.ts` 类型声明、`.env*` 模板）需让读者能回答「这个配置在哪生效、被谁消费」与「这个环境变量解析到哪个值、何时注入」。按 `todolist/05` §7.4.1 / 7.4.4 / 7.4.5 规范，对前端构建与运行链路配置做注释校准与深化，并补齐 `.env.example` 模板（与 `env.d.ts` 类型声明对齐）。

## What Changes

纯注释/模板变更，**不改变任何运行行为、接口契约、依赖版本**。覆盖文件：

- `vue-web-ui/vite.config.ts`：校准/深化「生效链路」注释，确保每条注释回答「生效位置 + 消费方 + 链路」：
  - `plugins` 链：每个插件声明其构建期作用（SFC 编译 → 原子 CSS → API 自动导入 → Naive UI 组件自动注册）
  - `server.proxy['/api']`：注明生效于 Vite dev server 中间件；链路为 `VITE_API_BASE_URL` 为空（request.ts 中 `?? ''`）时前端请求走同源 `/api`，由 dev server 转发到网关 8080；生产构建无此代理，必须由 `.env.production` 注入真实网关
  - `resolve.alias['@']`：注明生效于 Vite 打包器与 TS 路径解析，`@/xxx` → `src/xxx`
- `vue-web-ui/packages/api/src/request.ts`：校准 `baseURL: import.meta.env.VITE_API_BASE_URL ?? ''`（第 37 行）注释，明确 env 来源（`.env` 构建时静态注入）与 `?? ''` 兜底行为（走 dev server 同源代理 vs 生产必须注入网关）
- `vue-web-ui/packages/api/src/env.d.ts`：校准「环境变量声明与 `.env.example` 保持一致 + 类型声明用途」注释，明确新增变量须两端同步、禁止硬编码 URL
- **新增** `vue-web-ui/.env.example`：模板文件已存在（untracked，内容完善），纳入本变更作为正式交付物，确认其 5 个变量与 `env.d.ts` 对齐、每个变量带「被谁消费/何时生效」注释

> 现状说明：上述 3 个目标文件注释已基本满足要求（先前 `enrich-project-comments` 等已覆盖），本变更以**校准核对**为主，逐项对照任务文档验收清单确认，缺则补、不实则改，不无谓扩写。

## Capabilities

### New Capabilities

（无 —— 纯注释/模板变更，不引入新能力）

### Modified Capabilities

（无 —— 不改变任何既有能力的 REQUIREMENTS，代码行为不变，采用 `skip_specs: true`）

## Impact

- **affected modules（前端）**：`vue-web-ui/vite.config.ts`、`vue-web-ui/packages/api/src/request.ts`、`vue-web-ui/packages/api/src/env.d.ts`、`vue-web-ui/.env.example`（新增）
- **行为影响**：无。仅注释与模板文件变更，不触碰业务逻辑、接口签名、构建产出
- **验证方式**：`pnpm typecheck` 通过（注释不影响类型）；`git check-ignore vue-web-ui/.env.example` 确认模板可被 git 跟踪（根 `.gitignore` 第 82-84 行仅忽略 `.env`/`.env.local`/`.env.*.local`）

## Non-goals

- 不改变任何代码行为、构建配置、依赖版本（纯注释/模板）
- 不新增业务功能、不重构代码结构
- 不修改 `.env`/`.env.local` 等实际凭据文件（仅提供 `.env.example` 模板）
- 不处理 `fix-chinese-garbled-text`、`improve-comment-system` 等其它变更重叠的注释任务
- 不写翻译式注释（`// 端口`、`// 声明变量`），严格按 `todolist/05` §7.4.5 禁止项执行
- 不为已自解释的命名强行加注释