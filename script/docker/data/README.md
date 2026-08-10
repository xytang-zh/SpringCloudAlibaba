# docker/data 说明

> 本目录存放**基础设施容器的运行时数据**（bind mount），由 `../docker-compose.yml` 各服务挂载到容器内路径。
> 本目录整体被 `.gitignore` 忽略（`script/docker/data/`），不进入版本库。

## 目录与挂载

| 组件 | 宿主机目录 | 容器内路径 | 数据类型 |
|------|-----------|-----------|---------|
| MySQL | `data/mysql` | `/var/lib/mysql` | 业务库（nacos/spring-cloud-system/spring-cloud-blog/xxl_job） |
| Redis | `data/redis` | `/data` | AOF 持久化数据 |
| PostgreSQL | `data/postgres` | `/var/lib/postgresql` | 评论库（spring-cloud-blog） |
| Elasticsearch | `data/elasticsearch` | `/usr/share/elasticsearch/data` | 文章/评论索引 |
| MongoDB | `data/mongodb` | `/data/db` | spring-cloud-common / spring-cloud-blog 集合 |
| Nacos | `data/nacos` | `/home/nacos/logs` | 运行日志 |
| XXL-JOB | `data/xxl-job` | `/data/applogs` | 调度任务日志 |
| MinIO | `data/minio` | `/data` | 对象存储（私信图片/文件） |

## 初始化时机

- 容器**首次启动**（对应数据目录为空）时，官方镜像自动执行 `docker-entrypoint-initdb.d` 初始化脚本（建库/建表/种子数据）。
- **清卷重建**：删除 `data/{服务名}/` 目录后重启容器，即触发重新初始化（会丢该服务数据，谨慎操作）。
- 日常 `docker compose down` / `up`（不清 data 目录）数据保留。

## 运维命令

```bash
# 查看/备份某服务数据
docker exec -it blog-mysql mysql -uroot -proot -e "SHOW TABLES FROM \`spring-cloud-system\`;"
docker exec -it blog-postgres psql -U postgres -d "spring-cloud-blog" -c "\dt"
docker exec -it blog-mongodb mongosh -u root -p "${MONGO_INITDB_ROOT_PASSWORD}" --quiet --eval "db.getSiblingDB('spring-cloud-common').getCollectionNames()"

# 清空某服务数据并重建（该服务数据丢失）
rm -rf data/mysql
docker compose -f script/docker/docker-compose.yml up -d mysql
```