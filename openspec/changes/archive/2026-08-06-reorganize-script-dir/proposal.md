## Why

根目录 `docker/` 与 `scripts/` 两个基础设施/脚本目录并存，职责重叠（compose 编排与 SQL 初始化分处两处），且 init SQL 依赖 `zz-` 前缀 hack 保证执行顺序；`nacos-mysql-schema.sql` 缺少 `USE nacos`，容器首次自动初始化时 Nacos 建表会落入默认库 `sca_system`，导致 `zz-nacos-config.sql` 向 `nacos` 库写入配置时表不存在。参照 RuoYi 的 `script/` 单目录实践，将二者整合为一个 `script/` 目录，结构简洁、命名精简，并顺带修复 init SQL 顺序与目标库问题。

## What Changes

- 删除 `docker/` 与 `scripts/` 两个目录，新建根级 `script/` 目录
- `script/compose/`：`docker-compose.yml`（原 `docker-compose.infra.yml` 精简改名）+ `.env`（基础设施凭据，git 忽略）
- `script/sql/init/`：容器首次启动自动执行的 SQL，**数字前缀固化执行顺序**
  - `01-nacos-db.sql`（原 `nacos.sql`：创建 nacos 库与账号）
  - `02-nacos-schema.sql`（原 `nacos-mysql-schema.sql`：补 `USE nacos` 后建 Nacos 表）
  - `03-nacos-config.sql`（原 `zz-nacos-config.sql`：sca-dev 命名空间配置快照）
  - `04-sca-system.sql`（原 `sca-system-init.sql`：业务建表）
- `script/sql/manual/`：手动执行辅助 SQL（`seed.sql` 种子数据、`fix-mojibake.sql` 乱码修复）
- `script/CLAUDE.md`：合并 `docker/CLAUDE.md` 与 `scripts/README.md`（含种子账号说明、常用命令、规范）
- 更新根 `CLAUDE.md`、`spring-cloud-alibaba/CLAUDE.md` 中的旧路径引用（compose 命令、zz-nacos-config.sql 路径等）
- **BREAKING**：所有 `docker/compose/...`、`scripts/...` 路径替换为 `script/...`，引用这些路径的文档/命令随之失效

## Non-goals

- 不改变 compose 服务定义本身（MySQL/Redis/Nacos 的镜像、端口、健康检查等维持现状）
- 不新增 `script/bin/` 启动脚本目录（当前开发流程仅用 docker compose 命令，无 jar 启停需求）
- 不维护 `docs/` 内的旧路径引用（用户计划在任务完成后删除 `example/` 与 `docs/`，旧引用随文档删除自然失效）
- 不拆分 Windows/Linux 双版本 compose（当前单文件用 `127.0.0.1` 端口映射，跨平台通用）

## Capabilities

### New Capabilities

- `script-directory`: 定义根级 `script/` 目录布局（`compose/` 编排 + `sql/init/` 与 `sql/manual/` 两级 SQL），规定 init SQL 用数字前缀保证确定性执行顺序、Nacos 相关脚本必须作用于 `nacos` 库，作为基础设施初始化与运维的统一契约

### Modified Capabilities

- （无既有 spec 覆盖 `docker/scripts` 目录行为，本次为全新 capability）

## Impact

- **迁移**：`docker/` → `script/`（`docker/`、`scripts/` 整体删除）
- **compose 挂载路径**：`./init/sql` → `../sql/init`（`docker-compose.yml` 内 `volumes` 调整）
- **引用更新**：仓库根 `CLAUDE.md` §9.3/§5.3、`spring-cloud-alibaba/CLAUDE.md` §11.4 等；`docs/` 由用户自行删除
- **行为修复**：init SQL 执行顺序确定化（`01`→`02`→`03`→`04`）、`02-nacos-schema.sql` 指定 `nacos` 库，修复首启自动初始化的表缺失问题
- **无 Java/前端代码改动**；`.env` 保持 git ignored