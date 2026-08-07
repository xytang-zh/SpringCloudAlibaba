# docker/data 说明

> 本目录为**文档占位**，不实际存放数据。

本项目各中间件的数据持久化采用 **Docker 命名卷**（named volumes，见 `../docker-compose.yml` 的 `volumes:` 段），而非若依式的绑定挂载到项目目录。原因：

- 命名卷由 Docker 托管，**删除个别容器不丢数据**，重建容器数据仍在
- 性能更好，且不会把二进制数据文件混入项目目录（避免误提交、拖慢 IDE 扫描）
- 想清空重建时用 `docker compose down -v` 即可（会丢数据，谨慎执行）

各组件命名卷与容器内路径：

| 组件 | 命名卷 | 容器内路径 |
|------|--------|-----------|
| MySQL | `mysql-data` | `/var/lib/mysql` |
| Redis | `redis-data` | `/data` |
| PostgreSQL | `pg-data` | `/var/lib/postgresql` |
| Elasticsearch | `es-data` | `/usr/share/elasticsearch/data` |
| MongoDB | `mongo-data` | `/data/db` |
| Nacos | `nacos-logs` | `/home/nacos/logs` |
| XXL-JOB | `xxl-job-logs` | `/data/applogs` |

> 如需查看/备份数据，使用 `docker volume inspect <卷名>` 或 `docker exec -it <容器> ...` 进入容器查看。
> 若未来确实需要"数据直接落在项目目录以便拷走"，可改为绑定挂载到这里，但需同时更新 `.gitignore`。