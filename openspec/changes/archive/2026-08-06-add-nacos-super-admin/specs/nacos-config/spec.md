## MODIFIED Requirements

### Requirement: 敏感凭据外置环境变量

数据库密码、Redis 密码、Sa-Token JWT secret、Nacos 令牌等敏感值 MUST 通过 `${VAR:default}` 占位引用,由环境变量注入,禁止明文写入 Nacos 配置或本地 yml;默认值仅用于本地开发,生产必须显式注入。

**特例(学习项目)**:超级管理员的账号与密码(`security.super-admin.username` / `security.super-admin.password`,见能力 `super-admin-authentication`)允许以明文形式存储于 Nacos 服务级配置 `spring-cloud-auth.yaml`,不适用本条外置规则;除该特例外,其余敏感值一律遵守本条规则。该特例仅限 `spring-cloud-auth.yaml`,禁止扩散到共享配置或本地 `application.yml`。

Nacos 2.4.3 镜像中 `nacos.core.auth.plugin.nacos.token.secret.key` 由环境变量 `NACOS_AUTH_TOKEN` 提供(JWT secret key),`NACOS_AUTH_TOKEN_SECRET_KEY` 环境变量不被镜像读取。因此 `NACOS_AUTH_TOKEN` 必须为 Base64 编码且原始密钥 ≥32 字节(≥256 bits),禁止改为 UUID 或短串格式;`docker-compose.infra.yml` 中 `NACOS_AUTH_TOKEN: ${NACOS_AUTH_TOKEN_SECRET_KEY}` 的映射是正确且必须保留的(同一 secret 的两种引用)。

#### Scenario: 环境变量注入访问 Key
- **WHEN** 服务启动时环境变量提供 `MYSQL_PASSWORD`、`REDIS_PASSWORD`、`SA_TOKEN_JWT_SECRET`
- **THEN** 服务用注入值连接数据源/Redis/签发 Token,配置文件中无明文凭据

#### Scenario: JWT secret key 满足强度
- **WHEN** 检查 `.env` 中 `NACOS_AUTH_TOKEN_SECRET_KEY` 与 `docker-compose.infra.yml` 中 `NACOS_AUTH_TOKEN` 映射
- **THEN** `NACOS_AUTH_TOKEN` 为 Base64 值且 Base64 解码后 ≥32 字节,Nacos 容器可正常启动(`docker ps` 显示 healthy)

#### Scenario: 控制台命名空间访问正常
- **WHEN** 以 `nacos/nacos` 登录 Nacos 控制台并访问 public 与 `sca-dev` 命名空间
- **THEN** 不出现"没有 X 命名空间的访问权限"提示,接口返回 200

#### Scenario: 敏感值不落库(超管凭据豁免)
- **WHEN** 用 git 检索代码库中的明文密码/密钥占位
- **THEN** 仓库内仅出现 `${VAR:default}` 占位引用与 `security.super-admin.*` 的配置说明,不包含 `root` / `Abcd1234` 真实明文;超管凭据明文仅存在于 Nacos server 的 `spring-cloud-auth.yaml`