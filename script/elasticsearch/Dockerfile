# Elasticsearch 8.x + ik 中文分词插件专用镜像
# 版本锁定：ES 8.19.19（2026-08 时点 8.x 线最新 patch，含安全修复）
# ik 版本号必须与 ES 完全一致（analysis-ik 按 ES 版本分发）：
#   https://get.infini.cloud/elasticsearch/analysis-ik/{ES版本}
# 升级 ES 时同步更新下方两处版本号（FROM 与 install URL）

FROM docker.elastic.co/elasticsearch/elasticsearch:8.19.19

# 官方镜像默认以 elasticsearch 用户运行，安装插件需 root 权限
USER root
RUN bin/elasticsearch-plugin install --batch \
    https://get.infini.cloud/elasticsearch/analysis-ik/8.19.19
USER elasticsearch