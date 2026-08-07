## Context

当前 `docker/`（compose 编排 + init SQL）与 `scripts/`（手动 SQL + README）职责分散。`docker/compose/docker-compose.infra.yml` 将 `./init/sql:/docker-entrypoint-initdb.d:ro` 挂载，MySQL 官方镜像首次启动按文件名升序执行 init SQL。现存两个正确性隐患：

1. `nacos-mysql-schema.sql` 无 `USE nacos`，而容器默认库为 `sca_system`（`MYSQL_DATABASE`），建表会落入错误库；`zz-nacos-config.sql` 以 `USE nacos` 写配置，但该库无表，首启自动初始化实际会失败。
2. 执行顺序依赖 `zz-` 前缀 hack，语义不透明。

动机见 proposal.md - Why。目标结构（spec: script-directory）已定：`script/compose/` + `script/sql/{init,manual}/` + `script/CLAUDE.md`。

## Goals / Non-Goals

**Goals:**
- 单一 `script/` 目录承载全部基础设施编排与脚本，结构与命名简洁、自解释
- init SQL 用数字前缀固化确定性顺序，并修复目标库错误（Nacos 脚本显式 `USE nacos`）
- 保持 compose 服务定义、端口、凭据（.env）语义不变

**Non-Goals:**
- 不改 compose 服务配置（镜像/端口/健康检查）
- 不新增 `script/bin/` 启停脚本（无 jar 部署需求）
- 不更新 `docs/` 内旧路径（用户任务后自行删除 `example/` 与 `docs/`）
- 不拆分 Windows/Linux 双 compose 文件

## Decisions

### D1：`script/compose/` + `script/sql/{init,manual}/` 两级布局

将 compose 与 SQL 分离为 `compose/` 与 `sql/`，SQL 再按"容器自动执行 / 人工手动执行"拆 `init/` 与 `manual/`，与 `docker-entrypoint-initdb.d` 挂载目录一一对应，语义即所在目录。

- **备选 A**：`script/docker/` + `script/sql/`（完全仿 RuoYi）—— `docker/` 名与顶层目录同义重复，且本项目无 nginx/redis conf 与数据卷目录，层级冗余。
- **备选 B**：SQL 全部平铺 `script/sql/` —— 无法区分自动/手动，且 `04-nacos-config.sql` 必须在 schema 之后的关系只能靠前缀顺序人肉保证，不推荐。

### D2：两位数字前缀固化 init 顺序（`01-`~`04-`）

用语义化前缀替代 `zz-` hack：`01-nacos-db.sql`（建库建账号）→ `02-nacos-schema.sql`（建表）→ `03-nacos-config.sql`（写配置）→ `04-sca-system.sql`（业务表）。数字前缀同时表达依赖与顺序，且与 `docker-entrypoint-initdb.d` 的字典序升序天然一致。

- **备选**：仅改名不加前缀，靠 `nacos-account < nacos-config < nacos-schema` 的自然排序——失败，`nacos-config` 会排在 `nacos-schema` 之前，配置写入时表不存在。

### D3：`02-nacos-schema.sql` 补 `USE nacos;`

修复首启自动初始化时 Nacos 建表落入 `sca_system` 的问题。`03-nacos-config.sql` 已有 `USE nacos;`，保持一致。`04-sca-system.sql` 保持作用于默认库 `sca_system`。

- **备选**：在 compose 中给 mysql 额外挂一个 `USE` 引导脚本——引入额外文件，不如在 schema 文件头部显式声明直观。

### D4：compose 单文件更名 `docker-compose.yml`，`.env` 同目录

`docker-compose.infra.yml` → `docker-compose.yml`（去掉无区分度的 `.infra` 后缀），`.env` 随 compose 同置于 `script/compose/`，docker compose 自动加载同目录 `.env`，无需额外 `--env-file`。挂载路径同步改为 `../sql/init`。

### D5：`docs/` 旧路径引用不更新

`docs/07`、`docs/10`、`docs/11` 含旧路径引用，但用户明确计划任务后删除 `docs/` 与 `example/`，更新属无效劳动。仅更新存活文档：根 `CLAUDE.md`、`spring-cloud-alibaba/CLAUDE.md`。`docs/` 若最终保留，旧引用会失效——已列入风险。

## Risks / Trade-offs

- **[已初始化环境不重跑 init]** → 迁移后 `docker compose up` 因数据卷已存在不会重放 init SQL，`02` 的 `USE nacos` 修复对既有环境无效。→ 迁移任务中显式说明：既有环境需手动 `docker exec -i sca-mysql mysql -uroot -proot nacos < 02-nacos-schema.sql` 重放（仅当 nacos 库缺表时）。
- **[docs/ 若保留则引用失效]** → 根 CLAUDE.md 与 docs 对旧路径的引用脱节。→ 在根 CLAUDE.md 更新时清点所有存活引用；docs 由用户自行删除，风险自担。
- **[.env 路径迁移]**.env 被其他脚本/文档硬编码引用 → 预检 `docker/`、`scripts/` 外是否有引用 `.env` 绝对路径（当前仅 compose 内 `${VAR}` 引用，无外部硬编码）。
- **[git 历史]文件移动在 git 中显示为 delete+add 而非 rename**（Windows 大小写/目录变更）→ 采用 `git mv` 迁移保留 rename 追踪，最终提交前 `git status` 复核。

## Migration Plan

1. 以 `git mv` 迁移：`docker/compose/docker-compose.infra.yml` → `script/compose/docker-compose.yml`；`docker/compose/.env` → `script/compose/.env`；4 个 init SQL 按新名迁入 `script/sql/init/`；`scripts/*.sql` 迁入 `script/sql/manual/`。
2. 编辑 `script/compose/docker-compose.yml`：mysql `volumes` 挂载改为 `../sql/init:/docker-entrypoint-initdb.d:ro`。
3. 编辑 `02-nacos-schema.sql` 头部补 `USE nacos;`；确认 `03-nacos-config.sql` 已有 `USE nacos;`。
4. 合并 `docker/CLAUDE.md` 与 `scripts/README.md` 为 `script/CLAUDE.md`（含种子账号、命令、规范、新布局图）。
5. 更新根 `CLAUDE.md`（§9.3 命令、§5.3 端口表不变、§2 顶层结构图）与 `spring-cloud-alibaba/CLAUDE.md`（§11.4 zz-nacos-config.sql 路径）。
6. 删除 `docker/`、`scripts/` 空目录。
7. 验证：`docker compose -f script/compose/docker-compose.yml config -q`；`git status` 确认 rename 追踪；typecheck 不涉及。

## Open Questions

- 无。目标结构、命名、顺序均已由用户确认（AskUserQuestion：init/manual 分目录、`script/compose/docker-compose.yml` 单文件、暂不建 bin/、example/ 与 docs/ 用户自行删除）。