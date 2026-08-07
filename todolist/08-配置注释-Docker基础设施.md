# 08-配置注释-Docker基础设施

> 变更：`config-explain-comments`（openspec）
> 覆盖文件：`script/docker/docker-compose.yml`、`script/docker/.env`
> 注释规范：**先读 `05-配置注释规范与CLAUDE.md并入.md` §7.4.4**
> 与其他任务文件**无重叠**，可并行。

---

## 一、文件清单与注释要点

### 1. `script/docker/docker-compose.yml`

现有注释已覆盖端口映射与容器用途，本任务**深化环境变量的「消费方」**：

| 服务 | 环境变量 | 注释要点 |
|------|---------|---------|
| mysql | `NACOS_DB_PASSWORD` | 注入到 mysql 容器，被 `01-nacos-db.sh` 读取创建 nacos 账号 |
| mysql | `MYSQL_ROOT_PASSWORD` / `MYSQL_DATABASE` | 被 MySQL 官方镜像 entrypoint 消费，初始化 root 密码与默认库 |
| nacos | `NACOS_AUTH_ENABLE` / `NACOS_AUTH_TOKEN_SECRET_KEY` / `NACOS_AUTH_TOKEN` / `NACOS_AUTH_IDENTITY_*` | 注入到 nacos 容器，被镜像 JWT 认证/身份识别消费 |
| nacos | `SPRING_DATASOURCE_*` / `MYSQL_SERVICE_*` | 被 Nacos 持久化到 MySQL 的 DataSource 消费 |
| postgres | `POSTGRES_PASSWORD` | 被 PG 官方镜像 entrypoint 消费，初始化 postgres 超级用户密码 |
| elasticsearch | `ELASTIC_PASSWORD` / `xpack.security.*` | 被 ES 内部 security 插件消费；注意后端连 ES 用 `ES_PASSWORD`（需与 `ELASTIC_PASSWORD` 同值） |
| mongodb | `MONGO_INITDB_ROOT_*` | 被 Mongo 官方镜像 entrypoint 消费，初始化 root 用户 |
| xxl-job | `PARAMS` | 被 xxl-job Admin 镜像作为 Spring 启动参数消费（数据源指向 MySQL xxl_job 库） |

### 2. `script/docker/.env`

每个变量补「注入到 compose 的哪个 `${}`、对应哪个服务」注释。现有行头注释已说明用途，深化如下：

| 变量 | 注入点（compose `${}`） | 对应服务/消费方 |
|------|------------------------|----------------|
| `NACOS_AUTH_TOKEN_SECRET_KEY` | `nacos.environment.NACOS_AUTH_TOKEN_SECRET_KEY` 与 `NACOS_AUTH_TOKEN` | nacos 容器 JWT 认证 |
| `NACOS_AUTH_IDENTITY_VALUE` | `nacos.environment.NACOS_AUTH_IDENTITY_VALUE` | nacos 容器 serverIdentity |
| `NACOS_DB_PASSWORD` | `mysql.environment.NACOS_DB_PASSWORD` 与 `nacos.environment.MYSQL_SERVICE_PASSWORD` | mysql 容器（建 nacos 账号）+ nacos 容器（连 MySQL） |
| `POSTGRES_PASSWORD` | `postgres.environment.POSTGRES_PASSWORD` | postgres 容器 |
| `ELASTIC_PASSWORD` | `elasticsearch.environment.ELASTIC_PASSWORD` | es 容器；后端用 `ES_PASSWORD`（同值） |
| `MONGO_INITDB_ROOT_PASSWORD` | `mongodb.environment.MONGO_INITDB_ROOT_PASSWORD` | mongodb 容器 |

---

## 二、验收

```bash
# 注释不影响 YAML 语法
docker compose -f script/docker/docker-compose.yml config > /dev/null && echo OK

# 确认仅注释变更
git diff --stat
```

## 三、完成标准

- [ ] docker-compose.yml 各服务关键环境变量已标注「注入到哪个容器 + 被谁消费」
- [ ] .env 每个变量已标注「注入到 compose 哪个 `${}` + 对应服务」
- [ ] `docker compose config` 可解析