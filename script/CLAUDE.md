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
├── docker/                   基础设施编排 + 运行时数据
│   ├── docker-compose.yml    基础设施编排（8 件套，stack=blog-basis，容器 blog-* 前缀；全部凭据内联，见 §5）
│   └── data/                 容器运行时数据（bind mount，git 忽略，README 见 data/README.md）
├── elasticsearch/            ES ik 中文分词专用镜像
│   └── Dockerfile
└── sql/                      初始化脚本，按数据库分组（建库/建表/种子全由 docker-initdb 执行）
    ├── mysql/                MySQL 容器初始化脚本（逐文件挂载 01-07）
    │   ├── 01-nacos-db.sh    创建 nacos/spring-cloud-system/spring-cloud-blog 库与 nacos 账号
    │   ├── 02-nacos-schema.sql   Nacos 核心表（USE nacos）
    │   ├── 03-nacos-config.sql   sca-dev 命名空间配置快照（USE nacos）
    │   ├── 04-sca-system-tables.sql  spring-cloud-system 库业务表 + 三角色/菜单种子
    │   ├── 05-sca-blog-tables.sql   spring-cloud-blog 库业务表（blog_* 十表）
    │   ├── 06-xxl-job.sql     XXL-JOB 调度库（xxl_job 库，官方 8 表）
    │   ├── 07-sca-seed.sql    种子数据（用户/文章/互动，跨两库 USE 切换）
    │   └── fix-mojibake.sql   历史乱码修复（手动执行，无前缀，仅存档参考）
    ├── postgres/              PostgreSQL 容器初始化脚本
    │   └── 01-spring-cloud-blog.sql  建 spring-cloud-blog 评论库 + 评论三表（\connect 切换）
    └── mongodb/               MongoDB 容器初始化脚本
        └── 01-init-collections.js  spring-cloud-common（common_operation_log）
                                     + spring-cloud-blog（blog_article_draft/blog_article_browse_history）
```

> **命名约定**：带 `NN-` 数字前缀的脚本由容器首次启动**自动执行**（按文件名升序，前缀固化顺序）；无前缀的（`fix-mojibake.sql`）为**手动执行**脚本，不参与容器自动初始化。

> **建表归属现状**：建库、建表、索引、种子数据全部由 docker-initdb 脚本统一管理（1.1 变更 `infra-docker-managed`）；各服务已停用 Flyway（`db/migration` 目录移除），启动时直接使用 docker 已建好的表。

---

## 2. 组件清单（端口）

| 组件 | 端口 | 用途 |
|------|------|------|
| MySQL | 3306 | 业务主库（spring-cloud-system / spring-cloud-blog / nacos / xxl_job） |
| PostgreSQL | 5432 | 评论库（spring-cloud-blog，与 MySQL 侧 blog 库各引擎内同名） |
| Redis | 6379 | 分布式缓存 / Sa-Token 存储 |
| MongoDB | 27017 | 操作日志（spring-cloud-common）+ 草稿/浏览历史（spring-cloud-blog） |
| ElasticSearch | 9200 / 9300 | 文章+评论全文检索（含 ik 中文分词，仅检索索引） |
| Nacos | 8848 / 9848（gRPC） | 注册配置中心 |
| XXL-JOB Admin | 8099 | 调度中心（ES 增量同步 / 回写阅读量 / 归档操作日志） |
| Sentinel Dashboard | 8858 | 限流熔断（规划，未编排） |
| MinIO | 9000（API）/ 9001（控制台） | 对象存储（通用图片/文件上传） |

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
| `sql/mysql/`（compose 逐文件挂载 `01`~`07`，业务建表/种子并入 04/05/07） | MySQL 容器 | 01-nacos-db → 02-nacos-schema → 03-nacos-config → 04-system 表 → 05-blog 表 → 06-xxl-job → 07-seed |
| `sql/postgres/` | PG 容器 | 01-spring-cloud-blog（建 spring-cloud-blog 库 + 评论三表） |
| `sql/mongodb/` | MongoDB 容器 | 01-init-collections（建两库四集合） |

> MySQL 挂载采用**逐文件**方式：官方镜像 `docker-entrypoint.sh` 只遍历 initdb.d 直接子文件（不递归子目录），且 `fix-mojibake.sql` 为手动脚本**不可**自动执行。新增 MySQL 自动脚本后**必须**同步更新 compose 的 mysql 挂载列表。

已初始化环境如需重放：

```bash
# Nacos 配置快照（幂等，ON DUPLICATE KEY UPDATE）
docker exec -i blog-mysql mysql -uroot -proot < script/sql/mysql/03-nacos-config.sql
```

### 4.2 种子数据（docker-init 自动执行）

种子数据已并入 `07-sca-seed.sql`，由 MySQL 容器首次启动自动执行（幂等，`ON DUPLICATE KEY UPDATE`）。账号密码统一为 `Admin@123`（Argon2id 哈希，与后端 `PasswordEncoder` 参数一致）：

| 账号 | 角色 | 说明 |
|------|------|------|
| `admin` | admin | 管理员（角色码 admin，权限等级 99） |
| `root` | super_admin | 超级管理员（角色码 super_admin，权限等级 999） |
| `alice01` | user | 普通用户（含作者能力，由权限点授予） |
| `bobuser` | user | 普通用户 |
| `caroluser` | user | 普通用户 |

> `fix-mojibake.sql` 为历史乱码修复脚本（旧库旧表），数据库已由 docker 重建，仅存档参考。

---

## 5. 凭据内联约定（学习项目，无 .env）

本项目学习定位，全部基础设施凭据（账号/密码）**直接内联**在 `docker-compose.yml` 与 Nacos 配置快照（`03-nacos-config.sql`）中，无 `.env` 文件、无需任何环境变量注入，clone 后开箱即用（git 公开可见，此为本项目的明确取舍；上生产前必须全部替换为强随机值并清卷重建容器）。

| 组件 | 账号 | 密码 | 内联位置 |
|------|------|------|---------|
| MySQL root | `root` | `root` | compose + Nacos 快照（`${MYSQL_PASSWORD}` 处） |
| Redis | 无（requirepass） | `rootpass` | compose command + Nacos 快照 shared |
| Nacos 用户 | `nacos` | `nacos` | 4 个后端 application.yml + Nacos 快照 Dubbo 段 |
| Nacos JWT 密钥 | - | `zHpo3u3SQji1YUhvzrmuPhJ95Fg/skbeHTSff/qFJic=`（Base64 ≥32B） | compose nacos 段 |
| Nacos serverIdentity | - | `fa8a6eae4ee79b021ee7becf4bb261db` | compose nacos 段 |
| PostgreSQL postgres | `postgres` | `Postgres-2026-Dev` | compose + Nacos 快照 blog 段 |
| Elasticsearch elastic | `elastic` | `Elastic-2026-Dev` | compose（`ELASTIC_PASSWORD`）+ Nacos 快照 blog 段 |
| MongoDB root | `root` | `Mongo-2026-Dev` | compose + Nacos 快照 mongo uri 内嵌 |
| MinIO S3 | `sca-minio` | `Minio-2026-Dev` | compose + system application.yml `minio.*` |
| XXL-JOB Admin | - | `default_token` | Nacos 快照 xxl 段 |

> **修改凭据的口令**：以上任一密码改动，**必须**同步改 `docker-compose.yml` 对应行 + `03-nacos-config.sql` 对应内容（content 变更后重算该 dataId 的 md5）两处，并 `docker compose down -v && up -d` 清卷重建容器生效（容器首次初始化后密码固化在数据卷内，改环境/配置不重建不生效）。

---

## 6. 规范

1. 业务建库/建表/种子脚本**必须**写进本目录（`sql/{mysql,postgres,mongodb}/`），由 docker-initdb 统一管理；各服务**禁止**再引入 Flyway 迁移
2. 端口**必须**与仓库根 `CLAUDE.md` §5.3 端口表一致
3. 新建初始化脚本**必须**放入对应数据库目录（`sql/mysql/`、`sql/postgres/`、`sql/mongodb/`），自动执行脚本用 `NN-` 数字前缀固化顺序；Nacos 相关脚本**必须**以 `USE nacos;` 开头
   - **含中文的 MySQL 脚本**（`sql/mysql/*.sql`）**必须**在文件开头/`USE` 前声明 `SET NAMES utf8mb4;`，含中文的 `.sh` 脚本 `mysql` 调用**必须**带 `--default-character-set=utf8mb4`——容器内 mysql 客户端默认连接字符集为 latin1，缺此声明时中文会被双重编码乱码（修复见 `openspec/changes/fix-db-chinese-garbled`）；含中文的 PostgreSQL 脚本补 `SET client_encoding TO 'UTF8';` 兜底
4. 新增 MySQL 自动执行脚本后，**必须**同步更新 `docker/docker-compose.yml` 中 mysql 服务逐文件挂载列表
5. 无前缀脚本（`fix-mojibake.sql`）为手动执行，**禁止**加入 compose 挂载
6. 有状态容器数据**必须** bind mount 到 `docker/data/{服务名}/`（见 `docker/data/README.md`），该目录被 `.gitignore` 忽略；清库重建 = 删除对应 data 子目录后重启容器
7. 新增中间件**必须**同步更新本文件组件清单与根 CLAUDE.md 端口表
8. 凭据**必须**内联（学习项目取舍，git 可见），**禁止**再引入 `.env*` 凭据文件；`docker/data/{服务名}/` 数据卷目录**禁止**提交 git
9. ES 镜像版本（`elasticsearch/Dockerfile`）升级时，`FROM` 与 ik 安装 URL 两处版本号**必须**同步（ik 版本号与 ES 完全一致）