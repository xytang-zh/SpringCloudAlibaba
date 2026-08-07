## 1. 文件迁移（git mv 保留 rename 追踪）

- [x] 1.1 创建目标目录骨架：`script/compose/`、`script/sql/init/`、`script/sql/manual/`
- [x] 1.2 `git mv docker/compose/docker-compose.infra.yml script/compose/docker-compose.yml`（验收：`git status` 显示 rename）
- [x] 1.3 `git mv docker/compose/.env script/compose/.env`（`.env` 未跟踪，实际用普通 `mv`）
- [x] 1.4 `git mv docker/compose/init/sql/nacos.sql script/sql/init/01-nacos-db.sql`
- [x] 1.5 `git mv docker/compose/init/sql/nacos-mysql-schema.sql script/sql/init/02-nacos-schema.sql`
- [x] 1.6 `git mv docker/compose/init/sql/zz-nacos-config.sql script/sql/init/03-nacos-config.sql`（未跟踪，实际用普通 `mv`）
- [x] 1.7 `git mv docker/compose/init/sql/sca-system-init.sql script/sql/init/04-sca-system.sql`
- [x] 1.8 `git mv scripts/seed.sql script/sql/manual/seed.sql`
- [x] 1.9 `git mv scripts/fix-mojibake.sql script/sql/manual/fix-mojibake.sql`

## 2. 内容调整

- [x] 2.1 编辑 `script/compose/docker-compose.yml` mysql `volumes`：`./init/sql` → `../sql/init`（验收：`docker compose -f script/compose/docker-compose.yml config -q` 通过，挂载指向 `script/sql/init`）
- [x] 2.2 编辑 `script/sql/init/02-nacos-schema.sql` 头部补 `USE nacos;`（放在 license 注释之后、首个 CREATE TABLE 之前）（验收：首个非注释语句为 `USE nacos;`）
- [x] 2.3 复核 `script/sql/init/03-nacos-config.sql` 以 `USE nacos;` 开头（验收：grep 确认）；复核 `04-sca-system.sql` 无 `USE nacos`（验收：grep 确认）

## 3. 文档合并与引用更新

- [x] 3.1 合并 `docker/CLAUDE.md` 与 `scripts/README.md` 为 `script/CLAUDE.md`：新目录布局图、compose 文件路径（`script/compose/docker-compose.yml`）、端口表、init/manual SQL 用途、种子账号说明、常用命令（验收：覆盖原两文件全部要点，命令路径已更新）
- [x] 3.2 更新仓库根 `CLAUDE.md`：§2 顶层结构图（`docker/`、`scripts/` → `script/`）、§9.3 基础设施命令路径（验收：`grep -rn "docker/compose" CLAUDE.md` 无残留）
- [x] 3.3 更新 `spring-cloud-alibaba/CLAUDE.md`：§11.4 中 `docker/compose/init/sql/zz-nacos-config.sql` → `script/sql/init/03-nacos-config.sql`（验收：`grep -n "zz-nacos-config\|docker/compose" spring-cloud-alibaba/CLAUDE.md` 无残留）
- [x] 3.4 清点存活文档中其余旧路径引用（排除 `docs/` 与 `openspec/changes/archive/` 历史归档）（验收：根 CLAUDE.md、spring-cloud-alibaba/CLAUDE.md、script/CLAUDE.md 三处无 `docker/compose`、`scripts/` 残留）

## 4. 收尾与验证

- [x] 4.1 删除迁移后的空目录 `docker/` 与 `scripts/`（验收：`find docker scripts -type f` 无输出，目录移除）
- [x] 4.2 验证 init 顺序与命名：`ls script/sql/init/` 按 `01-`→`04-` 展示（验收：文件名与 spec 一致，无 `zz-` 前缀残留）
- [x] 4.3 验证 `.env` 未被误跟踪：`git status` 复查 `script/compose/.env` 不出现（验收：`.gitignore` 规则覆盖新路径或已有忽略生效）
- [x] 4.4 最终验证：`docker compose -f script/compose/docker-compose.yml config --quiet` 通过；`git status` 确认全部迁移为 rename、无遗漏文件