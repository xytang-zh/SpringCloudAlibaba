# TASK-01：启用 Flyway 自动迁移，业务表移交各服务管理

> 状态：✅ 已完成（主体已落地，本文件留存作历史决策依据）
> 前置：`script/` 目录重构已完成（上一轮）
> 关联：TASK-02（技术栈落位-服务端）——comment 服务的数据源切换

---

## 一、做什么（目标）

1. 让 `system`、`article`、`comment` 三个业务服务在**启动时自动执行 Flyway 迁移**建表，不再依赖容器 initdb 脚本建业务表。
2. 把 `script/sql/` 下的**业务建表脚本**（`04-spring-cloud-system.sql`、`05-spring-cloud-article.sql`、`01-spring-cloud-comment.sql` 的建表部分）移除，只保留基础设施脚本（Nacos 库、XXL-JOB 库、PG 建库、MongoDB 集合）。
3. 修正迁移脚本中的遗留问题（comment 的迁移脚本改 PG 方言、admin 密码哈希算法统一）。

## 二、为什么（背景与动机）

### 现状问题

| 问题 | 说明 |
|------|------|
| Flyway 未真正启用 | 各服务 `src/main/resources/db/migration/` 下有迁移脚本，但**没有任何服务声明 Flyway 依赖**（所有 pom 无 `flyway`），注释也写明"手动执行，未启用 Flyway 自动迁移" |
| 业务表靠容器建 | 业务表（`sys_user`、`t_article`、`t_comment` 等）目前由 `script/sql/mysql/04-05` 和 `script/sql/postgres/01` 在容器首次启动时建成，与"各服务用 Flyway 管理自己的表"的架构目标相悖 |
| auth 无迁移 | `spring-cloud-auth` 服务没有 `db/migration`（其表 `sys_user`、`sys_oauth2_client` 实际是 system 服务的表，auth 借用） |
| comment 迁移是 MySQL 方言 | `V1.0.0__init_comment_tables.sql` 用 MySQL 语法（`DATETIME`、`COMMENT`、`utf8mb4`），而 comment 的目标库是 PostgreSQL（见 TASK-02） |
| admin 密码算法不一致 | `script/sql` 容器建表写入的 admin 密码是 **Argon2id**（与后端一致），但 `V1.0.0__init_system_tables.sql` 写的是 **BCrypt**。移除容器建表后 admin 将无法登录 |

### 目标状态

```
各微服务（system/article/comment）
   └── 启动时 Flyway 自动跑 db/migration → 建表/迁移
script/sql/ 只保留基础设施脚本（nacos/xxl-job/PG建库/Mongo集合）
```

## 三、怎么做（实施步骤）

### 步骤 0：前置确认（已核实）

- 父 POM `spring-cloud-alibaba/pom.xml` 已 import `spring-boot-dependencies`，**Flyway 版本由 Spring Boot BOM 管理**（3.5.0 → Flyway 11.x），子模块加依赖**无需写版本号**，符合项目"版本统一在父 POM"的红线。
- Flyway 11.x 按数据库拆分了方言模块：MySQL → `flyway-mysql`，PostgreSQL → `flyway-database-postgresql`。

### 步骤 1：给各服务加 Flyway 依赖

| 服务 | 数据库 | 需要加的依赖 | 说明 |
|------|--------|-------------|------|
| `spring-cloud-system` | MySQL | `flyway-core` + `flyway-mysql` | 本任务内启用 |
| `spring-cloud-article` | MySQL | `flyway-core` + `flyway-mysql` | 本任务内启用 |
| `spring-cloud-comment` | PostgreSQL（目标） | `flyway-core` + `flyway-database-postgresql` | **只加依赖，`enabled` 先保持 false**，等 TASK-02 切 PG 数据源后再启用（避免 PG 方言脚本在 MySQL 上跑报错） |
| `spring-cloud-auth` | 无独立表 | 不加 | 表归 system 服务管理 |

> 依赖加在**各服务自己的 pom.xml** 的 `<dependencies>`，不写 `<version>`（由父 POM 的 BOM 管理）。

### 步骤 2：配置 Flyway

业务配置放 Nacos（遵循"业务配置必须在 Nacos"规范），在 `sca-dev` 命名空间的 `spring-cloud-{svc}.yaml` 中加：

```yaml
spring:
  flyway:
    enabled: true
    baseline-on-migrate: true        # 关键！现库 sca_system 非空（容器已建表），首次跑必须基线化，否则报 "Found non-empty schema"
    locations: classpath:db/migration # 默认位置，可省略
```

- `comment` 服务先写 `enabled: false`，TASK-02 切完 PG 再改 `true`。

### 步骤 3：修正迁移脚本

1. **`V1.0.0__init_system_tables.sql`（system 服务）**：
   - 把 admin 初始密码从 BCrypt 换成 **Argon2id** 哈希（与 `script/` 重构前 `04-sca-system.sql` 中的 `$argon2id$...` 一致，参数 memory=16384/iterations=3/parallelism=2）。
   - 原因：移除容器建表后，V1.0.0 是 admin 密码唯一来源；后端 `PasswordEncoder` 用 Argon2id，BCrypt 无法校验 → admin 登录失败。
   - ⚠️ 已初始化环境：V1.0.0 已执行过，改内容会导致 Flyway checksum 不匹配报错。处理方式见"风险与回滚"。
2. **`V1.0.0__init_comment_tables.sql`（comment 服务）**：把 MySQL 方言改写为 **PG 方言**（`DATETIME`→`TIMESTAMP`、去掉 `COMMENT '...'` 列注释换 `COMMENT ON COLUMN`、去掉 `utf8mb4` 表选项），对齐 `script/sql/postgres/01-spring-cloud-comment.sql` 的写法。**本任务只改脚本，不启用**（见步骤 2）。
3. **auth 服务**：不新增迁移（表归 system）。

### 步骤 4：验证 Flyway 生效

```bash
# 1. 清卷重建（会丢数据，验证前确认无重要数据）
docker compose -f script/docker/docker-compose.yml down -v
docker compose -f script/docker/docker-compose.yml up -d

# 2. 按顺序启动服务（system 先启动建表，auth 依赖表存在）
mvn spring-boot:run -pl spring-cloud-system -Dspring-boot.run.profiles=dev
# 观察启动日志：Flyway 迁移成功，建出 sys_user 等表

# 3. 验证表由 Flyway 建成（而非容器 initdb）
docker exec -i sca-mysql mysql -uroot -proot -e "use sca_system; show tables;"
# 同时确认 /docker-entrypoint-initdb.d 已无业务建表脚本
```

### 步骤 5：从 script/sql 移除业务建表

验证各服务启动能自动建表后：

| 文件 | 处理 |
|------|------|
| `script/sql/mysql/04-spring-cloud-system.sql` | **删除**（system 服务 Flyway 建表） |
| `script/sql/mysql/05-spring-cloud-article.sql` | **删除**（article 服务 Flyway 建表，`portal_content` 并入其迁移） |
| `script/sql/postgres/01-spring-cloud-comment.sql` | **精简为只建库**（保留 `CREATE DATABASE sca_comment`，删除建表语句；comment 服务 TASK-02 切 PG 后 Flyway 建表） |
| `script/sql/mysql/01~03-nacos-*.sql`、`06-xxl-job.sql` | 保留（基础设施） |
| `script/sql/mysql/seed.sql`、`fix-mojibake.sql` | 保留（手动脚本） |

> ⚠️ 调整「01-spring-cloud-comment.sql」后，`script/sql/postgres/` 目录只剩建库脚本，命名可改为 `01-init-db.sql` 更贴切（可选）。

### 步骤 6：同步文档

- `script/CLAUDE.md`：更新"业务表归属现状"说明（改为"已由各服务 Flyway 管理"）、移除业务建表脚本清单。
- OpenSpec `openspec/specs/script-directory/spec.md`：同步移除业务建表的 Scenario。
- 如有需要，更新 `spring-cloud-alibaba/CLAUDE.md` 中 db/migration 的说明。

## 四、验收标准

1. `system`、`article` 服务启动日志出现 Flyway 迁移成功输出，`sca_system` 库表由迁移脚本建成（重跑容器后表仍在）。
2. `script/sql/mysql/` 下不再有 `04/05` 业务建表脚本。
3. `admin` 用户用 Argon2id 密码可登录（`mvn test` 或调用登录接口验证）。
4. `docker compose config -q` 通过；`script/CLAUDE.md` 与实际目录一致。
5. comment 服务**未**启用 Flyway（`enabled: false`），其迁移脚本已为 PG 方言（供 TASK-02 使用）。

## 五、风险与回滚

| 风险 | 说明 | 应对 |
|------|------|------|
| 非空 schema 报错 | sca_system 已有表，Flyway 首次跑报 `Found non-empty schema without schema history` | 加 `baseline-on-migrate: true` |
| V1.0.0 checksum 不匹配 | 已初始化环境改过 V1.0.0 内容，Flyway 校验失败 | 最干净：`down -v` 清库重建；或 `mvn flyway:repair` / 手动删 `flyway_schema_history` 对应行 |
| admin 登录失败 | 移除 Argon2id 建表后，V1.0.0 的 BCrypt 无法被 Argon2id 校验 | 步骤 3.1 必须同步改 V1.0.0；改完清库重建验证 |
| 启动时序 | auth 不建表，依赖 system 先启动完成 Flyway | 开发环境手动保证 system 先启；生产用编排控制依赖 |
| comment 脚本错跑在 MySQL | 若 comment 的 PG 方言脚本在 MySQL 上执行会报错 | 步骤 2 中 comment 的 `enabled: false`，直到 TASK-02 切 PG |

**回滚**：如出现问题，恢复 `script/sql/mysql/04-05` 与 `01-spring-cloud-comment.sql` 原内容，Flyway 依赖移除即可回到容器建表模式。

---

## 六、涉及文件清单

```
spring-cloud-alibaba/pom.xml                                  （确认，无需改）
spring-cloud-system/pom.xml、spring-cloud-article/pom.xml      （加 flyway 依赖）
spring-cloud-comment/pom.xml                                   （加 flyway 依赖，enabled=false）
Nacos: spring-cloud-system.yaml / article.yaml / comment.yaml  （加 spring.flyway）
system 服务 V1.0.0__init_system_tables.sql                     （admin 改 Argon2id）
comment 服务 V1.0.0__init_comment_tables.sql                   （改 PG 方言）
script/sql/mysql/04-spring-cloud-system.sql                    （删除）
script/sql/mysql/05-spring-cloud-article.sql                   （删除）
script/sql/postgres/01-spring-cloud-comment.sql                （精简为只建库）
script/CLAUDE.md、openspec/specs/script-directory/spec.md      （同步文档）
```