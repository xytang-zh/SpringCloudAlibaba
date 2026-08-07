## 1. vite.config.ts 校准

> 模块路径：`vue-web-ui/vite.config.ts`
> 规范：`todolist/05` §7.4.1（三段式：用途｜生效：消费方｜链路）

- [x] 1.1 核对 `plugins` 链注释：每个插件注明构建期作用与声明顺序（SFC 编译 → 原子 CSS → API 自动导入 → Naive UI 组件自动注册），缺失/不实则补
- [x] 1.2 核对 `server.proxy['/api']` 注释：注明生效于 Vite dev server 中间件；链路为 `VITE_API_BASE_URL` 为空时请求走同源 `/api`，由 dev server 转发到网关 8080；生产构建无此代理必须配 `VITE_API_BASE_URL`
- [x] 1.3 核对 `resolve.alias['@']` 注释：注明生效于 Vite 打包器与 TS 路径解析，`@/xxx` → `src/xxx`

## 2. request.ts 与 env.d.ts 校准

> 模块路径：`vue-web-ui/packages/api/src/request.ts`、`vue-web-ui/packages/api/src/env.d.ts`

- [x] 2.1 核对 `request.ts` 第 37 行 `baseURL: import.meta.env.VITE_API_BASE_URL ?? ''` 注释：说明 env 来源（`.env` 构建时静态替换）与 `?? ''` 兜底行为（dev 走同源代理 / 生产必须由 `.env.production` 注入网关）
- [x] 2.2 核对 `env.d.ts`：确认顶部 JSDoc 已声明「与 `.env.example` 保持一致 + 新增变量两端同步 + 禁止硬编码 URL」，5 个变量注释与模板一致

## 3. .env.example 模板确认

> 模块路径：`vue-web-ui/.env.example`

- [x] 3.1 确认模板 5 个变量（`VITE_API_BASE_URL`/`VITE_SSO_SERVER_URL`/`VITE_WS_BASE_URL`/`VITE_APP_TITLE`/`VITE_APP_VERSION`）与 `env.d.ts` 一一对齐，每个变量含「被谁消费/何时注入」注释
- [x] 3.2 确认模板仅放占位空值，无真实凭据；`git diff` 复核

## 4. 验收

> 命令在 `vue-web-ui/` 下执行

- [x] 4.1 `pnpm typecheck` 通过（注释不影响类型）
- [x] 4.2 运行 `git check-ignore vue-web-ui/.env.example` 返回非忽略（exit≠0），模板可被 git 跟踪
- [x] 4.3 逐项过 `todolist/09` 完成标准，无遗漏