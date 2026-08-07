## Context

现状（参见 proposal.md — Why）：三个业务服务的 `db/migration/` 下已有迁移脚本但无 Flyway 依赖；业务表由容器 initdb 脚本（`script/sql/mysql/04-05`、`script/sql/postgres/01`）创建。关键既有事实：

- 父 POM `spring-boot-dependencies` 3.5.0 管理 Flyway 11.x，子模块加依赖**无需写版本号**（符合红线）。
- Flyway 11.x 按数据库拆分方言模块：MySQL → `flyway-mysql`，PostgreSQL → `flyway-database-postgresql`。
- `sca_system` 库由 compose 环境变量 `MYSQL_DATABASE: sca_system` 创建（MySQL 官方镜像），**不依赖** 04 脚本建库。
- Nacos 配置单一数据源为 `script/sql/mysql/03-nacos-config.sql` 快照（CLAUDE.md §11.4），业务配置修改必须同步该快照。
- 容器脚本 04 中 admin 密码已是 Argon2id（`$argon2id$v=19$m=16384,t=3,p=2$+27WTLFAqxSTRl5oyRAIjw$FDm+vGxZbK72A/m7fGobGmU6Kgg6RsyuHLHJnwyfXzc`），而 system `V1.0.0` 迁移脚本是 BCrypt。

## Goals / Non-Goals

**Goals:**
- system/article 启动时自动 Flyway 建表；comment 备好 PG 方言迁移但本阶段不启用（衔接 TASK-02）。
- 迁移脚本修正：admin 密码 Argon2id、comment PG 方言、`portal_content` 归 article。
- `script/sql/` 只保留基础设施脚本，compose 挂载同步清理。

**Non-Goals:**
- comment 数据源切 PG（TASK-02）、MongoDB/ES/XXL-JOB 接入。
- 已初始化数据库的存量数据保留（采用清库重建）。

## Decisions

### D1：Flyway 版本由 BOM 管理，不写 `<version>`

每个业务服务 `pom.xml` 的 `<dependencies>` 只写 `<groupId>`/`<artifactId>`。system/article 加 `flyway-core` + `flyway-mysql`；comment 加 `flyway-core` + `flyway-database-postgresql`。
- **替代方案**：父 POM `<properties>` 显式声明 `flyway.version`。**理由**：Spring Boot BOM 已管理 Flyway 版本且与 Boot 版本强绑定，自行声明会造成版本漂移；不写版本号符合"子模块禁止覆盖父 POM 依赖版本"红线。
- **comment 只加 PG 方言依赖而非 flyway-mysql**：若误将 `enabled` 置 true，Flyway 会因缺少 MySQL 方言快速失败，形成安全护栏，避免 PG 脚本误跑在 MySQL 上。

### D2：`spring.flyway` 配置放 Nacos，写在 `03-nacos-config.sql` 快照

在 `03-nacos-config.sql` 中 system/article/comment 三个服务级配置的 `spring:` 下新增：

```yaml
spring:
  flyway:
    enabled: true          # comment 为 false
    baseline-on-migrate: true
```

- **理由**：业务配置必须在 Nacos（红线），且 Nacos 配置单一数据源是 `03-nacos-config.sql` 快照，必须同步避免漂移。
- **落地方式**：改快照后重放 `03-nacos-config.sql`（幂等 `ON DUPLICATE KEY UPDATE`）或 Nacos 控制台手动改；apply 阶段以重放快照为准。
- **dynamic-datasource 兼容**：Spring Boot `FlywayAutoConfiguration` 绑定默认 `DataSource` bean（dynamic-datasource 注册的 `DynamicRoutingDataSource`），默认路由到 `primary: master`。**必须保证 Nacos 配置能正确解析并加载 master 数据源**（否则报 `dynamic-datasource can not find primary datasource`，见 D8/D9）。system/article 的 master 是 MySQL，Flyway 经 `DynamicRoutingDataSource` 连库执行。comment 当前 `enabled: false` 不会触发；TASK-02 切 PG 后其配置为普通 `spring.datasource`，Flyway 绑定新数据源。
- **共享库多服务必须独立 history 表 + baseline-version=0（实施验证）**：system/article 共享 `sca_schema` 库，若共用默认 `flyway_schema_history` 表，两服务都从 V1.0.0 起始会严重冲突（`Validate failed: Migrations have failed validation`）。因此各服务配置 `spring.flyway.table: flyway_schema_history_{svc}`。同时 `baseline-on-migrate: true` 在非空库（其他服务已建表）且无本服务 history 表时，会把本服务 baseline 到默认版本 1 从而**跳过 V1.0.0**，导致后续 V1.1.0 的 `ALTER` 因表不存在而失败；故必须 `baseline-version: 0`，保证 baseline 不跳过任何版本。

### D3：`portal_content` 归 article 服务，从 system V1.0.0 移除

system `V1.0.0` 第 8 节移除 `portal_content` 建表段；article 迁移脚本新增 `portal_content` 建表（取自 `05-spring-cloud-article.sql` 的 DDL）。
- **替代方案**：保留在 system V1.0.0，article 不新增。**理由**：`portal_content` 是公开内容表，语义归博客文章域（article）；且容器脚本 04 已裁剪掉它（由 05 建），移除 system 段对当前环境无破坏，归属清晰后避免两个服务管理同一张表。

### D4：admin 密码从 BCrypt 改 Argon2id（明文 Admin@123）

system `V1.0.0` 的 admin INSERT 密码替换为 Argon2id 哈希，并同步更新 `sys_user.password` 列注释（"BCrypt 加密存储" → "Argon2id 哈希存储"）。**明文为 `Admin@123`**（哈希 `$argon2id$v=19$m=16384,t=3,p=2$DiiuHn4EwitHMUJ/h53PJg$...`），与 `seed.sql`、`script/CLAUDE.md` 的种子密码约定一致（已用 `PasswordEncoder` 实测验证匹配）。注意：`script/sql/mysql/04-spring-cloud-system.sql` 旧哈希对应明文 `admin123`，但该脚本已删除，admin 密码唯一来源为 V1.0.0。
- **替代方案**：保留 BCrypt 靠 `seed.sql` 覆盖。**理由**：删除容器建表后 V1.0.0 是 admin 密码唯一初始化来源，后端 `PasswordEncoder` 用 Argon2id，BCrypt 无法校验 → admin 登录失败；`seed.sql` 是手动脚本，不满足"清库重建即可用"。

### D5：验证采用清库重建（`down -v`），`baseline-on-migrate` + `baseline-version: 0` 兜底

改过的 V1.0.0（system 移除 portal_content、改 Argon2id）与已执行环境 checksum 不匹配，最干净的方式是 `down -v` 清卷重建，使 Flyway 从 V1.0.0 全量执行。`baseline-on-migrate: true` 用于兜底"库非空但无本服务 history 表"的首次跑场景；**必须配 `baseline-version: 0`**（共享库下其他服务已建表，默认 baseline 到 1 会跳过本服务 V1.0.0，见 D2）。
- **替代方案**：`mvn flyway:repair` / 手动删 `flyway_schema_history` 行。**理由**：repair 只重置 checksum 不重跑，无法让已跳过的 V1.0.0 重新写入 Argon2id 密码；清库重建最符合"业务表由 Flyway 一键建成"的验收目标。

### D6：删除 04/05 脚本必须同步清理 compose 挂载

`script/docker/docker-compose.yml` 中 mysql 服务对 `04-spring-cloud-system.sql`、`05-spring-cloud-article.sql` 的两行逐文件挂载必须删除，否则 compose 因挂载源文件不存在而报错。`01-spring-cloud-comment.sql` 精简为只建库（`CREATE DATABASE sca_comment`），保留挂载。

### D7：comment 迁移脚本按 `script/sql/postgres/01` 对齐 PG 方言

`V1.0.0__init_comment_tables.sql` 改写要点：`DATETIME`→`TIMESTAMP`；列内 `COMMENT '...'`→表尾 `COMMENT ON TABLE/COLUMN`；`DEFAULT CHARACTER SET utf8mb4` 删除；`UNIQUE KEY uk_x (...)`→`CONSTRAINT uk_x UNIQUE (...)`。结构对齐 `script/sql/postgres/01-spring-cloud-comment.sql`（本文件删除建表段前的内容）。

### D8：Nacos 配置快照必须 `SET NAMES utf8mb4` 防双重编码（实施验证）

重放 `03-nacos-config.sql` 时若 mysql 客户端连接字符集非 utf8mb4，UTF-8 中文注释会被双重编码（`C3A6E280A2...`），Nacos 返回的 YAML 含非法字节，客户端 snakeyaml 抛出 `ReaderException: special characters are not allowed`，**整个配置段（含 datasource）加载失败**，最终导致 `dynamic-datasource can not find primary datasource`。修复：`03-nacos-config.sql` 在 `USE nacos;` 后加 `SET NAMES utf8mb4;`（已固化），重放后必须重启 nacos 使服务端重新 dump。

### D9：Nacos 认证用户缺失导致配置拉取 403（实施验证）

Nacos 开启认证（`NACOS_AUTH_ENABLE=true`）但 `users` 表为空时，服务端对配置读取返回 `403 user not found`，客户端拿不到任何 Nacos 配置，同样导致 datasource 加载 0 个。服务端通过 `spring.cloud.nacos.username/password`（默认 `nacos/nacos`）认证。修复：在 `02-nacos-schema.sql` 末尾固化默认用户 `nacos`（BCrypt("nacos")）与 `ROLE_ADMIN` 角色（已固化，清卷重建后自动恢复）；`03-nacos-config.sql` 开头也幂等插入该用户兜底。

## Risks / Trade-offs

| 风险 | 应对 |
|------|------|
| 已初始化环境 V1.0.0 checksum 不匹配 → Flyway 启动失败 | `down -v` 清库重建（D5）；已建档环境的回滚见 Migration Plan |
| 非空 schema 无 history 表 → `Found non-empty schema` | `baseline-on-migrate: true`（D2） |
| comment 的 PG 脚本误跑在 MySQL | comment `enabled: false` + 只加 PG 方言依赖（D1） |
| admin 登录失败（BCrypt 无法被 Argon2id 校验） | V1.0.0 同步改 Argon2id（D4），清库重建后验证登录 |
| auth 服务不建表，依赖 system 先启动完成 Flyway | 开发环境手动保证 system 先启；生产用编排控制依赖（非本变更范围） |
| 删除 04/05 后 compose 因挂载文件缺失报错 | 同步删除挂载行（D6） |
| 只改 Nacos 控制台而漏改 `03-nacos-config.sql` 快照 → 配置漂移 | 以快照为唯一数据源，改快照并重放（D2） |

## Migration Plan

1. **改后端**：三个服务 `pom.xml` 加 Flyway 依赖（D1）。
2. **改配置**：`03-nacos-config.sql` 三个服务级配置加 `spring.flyway`（D2），重放 SQL。
3. **改迁移脚本**：system V1.0.0（去 portal_content、改 Argon2id）；article 迁移新增 portal_content；comment V1.0.0 改 PG 方言（D3/D4/D7）。
4. **清理脚本目录**：删 `04`/`05`；`postgres/01` 精简为只建库；compose 删 04/05 挂载行（D6）。
5. **验证**：`docker compose config -q` → `down -v` + `up -d` → 按序启动 system → article → comment → 检查 Flyway 日志、`show tables`、admin Argon2id 登录。
6. **同步文档**：`script/CLAUDE.md`、`script-directory` spec（已随本 change delta）。

**回滚**：恢复 `04`/`05` 脚本与 compose 挂载、恢复 `postgres/01` 建表段、移除三个服务 Flyway 依赖、恢复 Nacos `spring.flyway` 配置段，即回到容器建表模式。

## Open Questions

- 无阻塞性问题。Nacos 配置落地细节（重放快照 vs 控制台手工改）在 apply 阶段按"改快照并重放"执行，若重放环境异常再判断。