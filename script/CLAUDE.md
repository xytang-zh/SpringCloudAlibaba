# CLAUDE.md — script 基础设施与脚本目录

> 本文档面向 AI 编码助手，用于在 `script/` 目录下工作时提供基础设施约束、组件清单、SQL/JS 脚本说明与运维命令。
> 工作前**必须**先读取仓库根 [`../CLAUDE.md`](../CLAUDE.md)。

---

## 1. 目录定位与布局

`script/` 是基础设施编排与辅助脚本的统一存放位置，项目全部中间件由此一键启动（共 8 件：MySQL/Redis/Nacos/PostgreSQL/Elasticsearch/MongoDB/XXL-JOB/MinIO）。

布局原则：**编排在 `docker/`，镜像定制在 `elasticsearch/`，初始化脚本按数据库分组在 `sql/`**。

```
script/
├── CLAUDE.md                 本文件（目录契约 + 运维说明）
├── docker/                   基础设施编排 + 数据卷说明
│   ├── docker-compose.yml    基础设施编排（7 件套）
│   ├── .env                  基础设施凭据（Nacos/PG/ES/Mongo 密码，git 忽略）
│   └── data/                 数据卷说明（README，命名卷托管数据，不实际存此）
├── elasticsearch/            ES ik 中文分词专用镜像
│   └── Dockerfile
└── sql/                      初始化脚本，按数据库分组
    ├── mysql/                MySQL 容器初始化脚本
    │   ├── 01-nacos-db.sh    创建 nacos 库与账号（shell，需读取环境变量）
    │   ├── 02-nacos-schema.sql   Nacos 核心表（USE nacos）
    │   ├── 03-nacos-config.sql   sca-dev 命名空间配置快照（USE nacos）
    │   ├── 06-xxl-job.sql     XXL-JOB 调度库（xxl_job 库，官方 8 表）
    │   ├── seed.sql           种子数据（手动执行，无前缀）
    │   └── fix-mojibake.sql   历史乱码修复（手动执行，无前缀）
    ├── postgres/              PostgreSQL 容器初始化脚本
    │   └── 01-spring-cloud-comment.sql  comment 服务建库（sca_comment 库，建表由 Flyway）
    └── mongodb/               MongoDB 容器初始化脚本
        └── 01-init-collections.js  sca_log 库集合（operation_log/behavior_trace/article_draft）
```

> **命名约定**：带 `NN-` 数字前缀的脚本由容器首次启动**自动执行**（按文件名升序，前缀固化顺序）；无前缀的（`seed.sql`、`fix-mojibake.sql`）为**手动执行**脚本，不参与容器自动初始化。

> **业务表归属现状**：业务表已由各微服务在启动时通过 Flyway 自动迁移创建（system/article 的迁移脚本位于各服务 `src/main/resources/db/migration/`），本目录不再包含业务建表脚本。comment 服务 PG 方言迁移脚本已备好，待数据源切换后启用（TASK-02）。

---

## 2. 组件清单（端口）

| 组件 | 端口 | 用途 |
|------|------|------|
| MySQL | 3306 | 业务主库（sca_system 库：auth/system/article） |
| PostgreSQL | 5432 | 评论库（sca_comment） |
| Redis | 6379 | 分布式缓存 / Sa-Token 存储 |
| MongoDB | 27017 | 操作日志 / 行为埋点 / 文章草稿箱（sca_log） |
| ElasticSearch | 9200 / 9300 | 文章+评论全文检索（含 ik 中文分词，仅检索索引） |
| Nacos | 8848 / 9848（gRPC） | 注册配置中心 |
| XXL-JOB Admin | 8099 | 调度中心（ES 增量同步 / 回写阅读量 / 归档操作日志） |
| Sentinel Dashboard | 8858 | 限流熔断（规划，未编排） |
| MinIO | 9000（API）/ 9001（控制台） | 对象存储（私信图片/文件上传，sca-chat 桶） |

> Sentinel 等已在端口表规划但**未加入 compose**，落地时补齐并同步本表。

---

## 3. 常用命令

```bash
# 启动基础设施容器（7 件套）
docker compose -f script/docker/docker-compose.yml up -d

# 首次构建 ES ik 镜像（compose up 会自动构建，也可手动）
docker compose -f script/docker/docker-compose.yml build elasticsearch

# 查看容器状态
docker compose -f script/docker/docker-compose.yml ps

# 查看日志
docker compose -f script/docker/docker-compose.yml logs -f {service}

# 停止并清理
docker compose -f script/docker/docker-compose.yml down

# 清卷重建（重新执行全部初始化脚本，会丢数据）
docker compose -f script/docker/docker-compose.yml down -v
docker compose -f script/docker/docker-compose.yml up -d
```

---

## 4. SQL/JS 脚本说明

### 4.1 自动执行（容器首次启动）

各库目录挂载到对应容器的 `docker-entrypoint-initdb.d`，首次启动（或清卷后重建）按文件名升序执行。

| 目录 | 挂载到 | 执行顺序 |
|------|--------|---------|
| `sql/mysql/`（compose 逐文件挂载 `01`~`06`，业务建表 04/05 已删除） | MySQL 容器 | 01-nacos-db → 02-nacos-schema → 03-nacos-config → 06-xxl-job |
| `sql/postgres/` | PG 容器 | 01-spring-cloud-comment（建 sca_comment 库，建表由 comment 服务 Flyway） |
| `sql/mongodb/` | MongoDB 容器 | 01-init-collections（建 sca_log 三集合） |

> MySQL 挂载采用**逐文件**方式：官方镜像 `docker-entrypoint.sh` 只遍历 initdb.d 直接子文件（不递归子目录），且 `seed.sql`/`fix-mojibake.sql` 为手动脚本**不可**自动执行。新增 MySQL 自动脚本后**必须**同步更新 compose 的 mysql 挂载列表。

已初始化环境如需重放：

```bash
# Nacos 配置快照（幂等，ON DUPLICATE KEY UPDATE）
docker exec -i sca-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql
```

### 4.2 手动执行（sql/mysql/ 下无前缀脚本）

| 脚本 | 用途 |
|------|------|
| `seed.sql` | 用户中心 dashboard 测试种子数据（用户/文章/专栏/互动/关注；评论数据已随评论表迁至 PostgreSQL，见 comment 服务） |
| `fix-mojibake.sql` | 修复历史中文乱码（UTF-8 → Latin-1 双重编码） |

种子数据账号密码统一为 `Admin@123`（Argon2id 哈希，与后端 `PasswordEncoder` 参数一致）。

| 账号 | 角色 | 说明 |
|------|------|------|
| `admin`（或 `superadmin`） | ADMIN | 管理员，可看到用户中心 + 管理菜单（统计/审核/用户管理） |
| `alice01` | AUTHOR | 作者，发布了多篇文章与专栏 |
| `bobuser` | USER | 普通用户，有评论/点赞/收藏/关注 |
| `caroluser` | USER | 普通用户，有评论/点赞/收藏/关注 |

执行（需先启动后端服务完成 Flyway 建表；**必须**用 utf8mb4 连接，否则中文字符双重编码乱码）：

```bash
mysql -uroot -proot --default-character-set=utf8mb4 sca_system < script/sql/mysql/seed.sql
```

> 脚本使用 `ON DUPLICATE KEY UPDATE`，可重复执行；`admin` 用户的密码会用 Argon2id 哈希覆盖 `V1.0.0` 初始化时写入的 BCrypt 哈希（BCrypt 无法被 Argon2id 校验）。

---

## 5. 所需 .env 变量清单

`script/docker/.env` 存放全部基础设施凭据（git ignored），缺失任一必需变量时 compose 启动直接报错（`?必须在 .env 设置`）。

| 变量 | 用途 | 开发默认值（示例） |
|------|------|-------------------|
| `NACOS_AUTH_TOKEN_SECRET_KEY` | Nacos JWT secret（Base64 ≥32 字节） | 见 .env 实际值 |
| `NACOS_AUTH_IDENTITY_VALUE` | Nacos serverIdentity 身份值 | 见 .env 实际值 |
| `NACOS_DB_PASSWORD` | Nacos 持久化 MySQL nacos 用户密码 | `Nacos-2026-Dev` |
| `POSTGRES_PASSWORD` | PostgreSQL 超级用户 postgres 密码 | `Postgres-2026-Dev` |
| `ELASTIC_PASSWORD` | Elasticsearch elastic 用户密码 | `Elastic-2026-Dev` |
| `MONGO_INITDB_ROOT_PASSWORD` | MongoDB root 用户密码 | `Mongo-2026-Dev` |
| `MINIO_ROOT_USER` | MinIO root 账号（S3 API 9000 / 控制台 9001） | `sca-minio` |
| `MINIO_ROOT_PASSWORD` | MinIO root 密码（后端 `${MINIO_ACCESS_KEY}/${MINIO_SECRET_KEY}` 同值注入） | `Minio-2026-Dev` |
| `XXL_JOB_ADMIN_ADDRESSES` | XXL-JOB Admin 地址（服务端执行器注册用） | `http://127.0.0.1:8099/` |
| `XXL_JOB_ACCESS_TOKEN` | XXL-JOB Admin 与执行器共享令牌（两端一致，默认空） | （空） |
| `XXL_JOB_EXECUTOR_LOG_PATH` | XXL-JOB 执行器任务日志目录 | `./logs/xxl-job/jobhandler` |
| `ES_PASSWORD` | 后端服务 ES 客户端密码（Nacos 配置 `spring.elasticsearch.password` 注入，**必填**否则连不上） | `Elastic-2026-Dev` |

> XXL_JOB 三项由后端服务经 Nacos 配置读取（`03-nacos-config.sql` 中 `xxl.job.*`），有开发默认值，非 compose 必需；生产环境如给 Admin 配置 accessToken 则服务端必须一致。
> `ES_PASSWORD` 由后端 article/comment 服务经 Nacos 的 `spring.elasticsearch.password` 占位符 `${ES_PASSWORD:}` 读取，默认空串会导致 ES 认证失败，**必须**在启动环境注入（可与 `ELASTIC_PASSWORD` 同值，两者均为 elastic 用户密码）。
> 生产环境必须替换为强随机值，且**禁止**提交 .env 到 git。

---

## 6. 规范

1. **禁止**把业务数据库迁移脚本写进本目录（业务表由各服务 `src/main/resources/db/migration/` 的 Flyway 脚本管理，本目录只放基础设施脚本）
2. 端口**必须**与仓库根 `CLAUDE.md` §5.3 端口表一致
3. 新建初始化脚本**必须**放入对应数据库目录（`sql/mysql/`、`sql/postgres/`、`sql/mongodb/`），自动执行脚本用 `NN-` 数字前缀固化顺序；Nacos 相关脚本**必须**以 `USE nacos;` 开头
4. 新增 MySQL 自动执行脚本后，**必须**同步更新 `docker/docker-compose.yml` 中 mysql 服务逐文件挂载列表
5. 无前缀脚本（`seed.sql`、`fix-mojibake.sql`）为手动执行，**禁止**加入 compose 挂载
6. 容器卷**必须**使用命名卷持久化（见 `docker/data/README.md`），便于备份与清卷重建
7. 新增中间件**必须**同步更新本文件组件清单与根 CLAUDE.md 端口表
8. `.env`（`docker/.env`）含基础设施凭据，**禁止**提交到 git
9. ES 镜像版本（`elasticsearch/Dockerfile`）升级时，`FROM` 与 ik 安装 URL 两处版本号**必须**同步（ik 版本号与 ES 完全一致）