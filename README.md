# sca-fullstack-lab · 企业级一体化智能管理平台

> 一个从 0 到 1 落地的 **Spring Cloud Alibaba + Vue 3 前后端分离 Monorepo** 学习项目。
> 用真实业务场景串起主流技术栈，代码带详细中文注释，适合想系统学习微服务与工程化实践的开发者。

---

## 项目简介

本项目以「博客 + 用户中心 + 管理后台」为业务载体，实践一套完整的微服务架构：`网关 + 认证中心 + 业务服务` 三层拆分，Nacos 注册配置中心、Sa-Token 认证授权、多数据库（MySQL / PostgreSQL / MongoDB / Elasticsearch）协同、XXL-JOB 定时调度，前端采用 Vue 3 + Naive UI 单应用承载公开浏览与登录后用户中心。

**学习目标**：让每个技术栈都用在「正确的位置」——架构干净、代码有注释、面试能讲清取舍。

## 功能特性

- **博客域**：文章 CRUD + Markdown 编辑（md-editor-v3）、标签分类、点赞/收藏/阅读量、评论嵌套回复、全文检索（Elasticsearch + ik 中文分词）
- **用户中心**：登录/注册/验证码、个人主页、我的文章/草稿箱/收藏/点赞/评论/关注、浏览历史
- **管理后台**：用户管理、角色菜单（RBAC）、文章/评论管理、数据统计、服务器监控、操作日志
- **基础设施**：Nacos 注册配置中心、Sa-Token 单点会话、Redis 分布式缓存与锁、XXL-JOB 任务调度（ES 增量同步 / 阅读量回写 / 日志归档）
- **工程化**：Checkstyle 阿里规范强校验、OpenSpec 规格驱动开发、全链路 TraceId、统一响应体 `R<T>`

## 技术栈

| 层次 | 技术 |
|------|------|
| 后端框架 | Spring Boot 3.5 · Spring Cloud 2025.0 · Spring Cloud Alibaba 2025.0.0.0 · JDK 21 |
| 认证授权 | Sa-Token 1.44（登录/权限/踢人下线） |
| ORM / 数据 | MyBatis-Plus 3.5.9 · dynamic-datasource 4.3.1 · ShardingSphere 5.5.2 |
| 数据库 | MySQL · PostgreSQL 18 · MongoDB 8 · Elasticsearch 8.19.19（ik 分词） |
| 中间件 | Nacos · Redis + Redisson + Caffeine · XXL-JOB 3.4.2 · MinIO · Sentinel |
| 前端 | Vue 3.5 · TypeScript 5.5 · Vite 5 · Naive UI · Pinia · Vue Router · UnoCSS · ECharts · pnpm 9 |
| 工程基建 | springdoc-openapi + Knife4j · Testcontainers · ArchUnit · WireMock · OpenSpec |

> 完整版本基线见 [`CLAUDE.md`](./CLAUDE.md) §3 技术栈基线表（以后端父 POM `<properties>` 与前端 package.json 为准）。

## 架构概览

```
                    ┌──────────────────────┐
                    │  前端 Vue3 单应用      │  @sca/web · :5173
                    │  (公开博客 + 用户中心)  │
                    └──────────┬───────────┘
                               │ /api/**  Authorization: Bearer
                    ┌──────────▼───────────┐
                    │ 网关 spring-cloud-    │  :8080  路由/鉴权/CORS/TraceId
                    │ gateway               │
                    └───┬───────┬──────────┘
                        │       │
               ┌────────▼──┐   ┌▼──────────────┐
               │ 认证中心   │   │ 业务服务        │
               │ auth :8081│   │ system :8082   │  RBAC/监控/日志归档
               │ 登录/注册  │   │ blog   :8093   │  文章/评论/检索/任务
               └───────────┘   └──────┬────────┘
                                      │
              MySQL ── 业务主库 │ PostgreSQL ── 评论库 │ MongoDB ── 日志/草稿
              Elasticsearch ── 全文检索 │ Redis ── 缓存/锁 │ Nacos ── 注册配置
```

- **统一响应体** `R<T>`：`{code, message, data, timestamp, traceId}`，`code=200` 成功
- **雪花 ID** 序列化为 String，前端一律用 `string` 类型接收（避免 JS 精度丢失）
- **认证头透传**：`Authorization` 前端→网关；`X-Login-Id` / `X-Trace-Id` 网关→下游（不透传原始 Token）

## 快速开始

### 1. 启动基础设施

```bash
docker compose -f script/docker/docker-compose.yml up -d
```

启动 MySQL / PostgreSQL / Redis / MongoDB / Elasticsearch / Nacos / MinIO / XXL-JOB-Admin 等。

> 学习项目所有凭据**直接内联**在 `docker-compose.yml` 与 Nacos 配置快照中（无 `.env`、无需环境变量），**零配置开箱即用**；凭据清单与修改口令见 `script/CLAUDE.md` §5。

### 2. 启动后端

```bash
# 编译整个聚合工程（含 checkstyle 校验）
mvn clean install -DskipTests

# 逐个启动服务（开发模式，无需配置任何环境变量，凭据全部内联在 compose 与 Nacos 配置快照）
mvn spring-boot:run -pl spring-cloud-gateway -Dspring-boot.run.profiles=dev
mvn spring-boot:run -pl spring-cloud-auth -Dspring-boot.run.profiles=dev
mvn spring-boot:run -pl spring-cloud-services/spring-cloud-system -Dspring-boot.run.profiles=dev
mvn spring-boot:run -pl spring-cloud-services/spring-cloud-blog -Dspring-boot.run.profiles=dev
```

### 3. 启动前端

```bash
cd vue-web-ui
pnpm install
pnpm dev        # http://localhost:5173
```

### 4. 常用命令

| 操作 | 命令 |
|------|------|
| 后端编译 | `mvn clean install -DskipTests` |
| 单模块测试 | `mvn clean test -pl spring-cloud-auth -am` |
| 前端类型检查 | `pnpm typecheck` |
| 前端构建 | `pnpm build` |
| 基础设施启停 | `docker compose -f script/docker/docker-compose.yml up -d / down` |

## 目录结构

```
sca-fullstack-lab/
├── spring-cloud-alibaba/       后端聚合工程（网关 + 认证中心 + 2 业务服务 + 8 公共子模块）
│   ├── spring-cloud-gateway/   网关（路由/鉴权/CORS）
│   ├── spring-cloud-auth/      认证中心（登录/注册/验证码）
│   ├── spring-cloud-services/  业务服务聚合
│   │   ├── spring-cloud-system/  平台能力（RBAC/监控/日志归档）· :8082
│   │   └── spring-cloud-blog/    博客域（文章/评论/检索/任务）· :8093
│   └── spring-cloud-common/    公共能力下沉（core/web/mybatis/redis/satoken/dubbo/mongo/xxljob）
├── vue-web-ui/                前端 Monorepo（单应用 @sca/web + 5 共享包）
│   ├── src/                   应用代码（views/router/store/layouts/components）
│   └── packages/              共享包（api/types/utils/ui/uno-preset）
├── script/                    基础设施编排（docker-compose / SQL 初始化 / ES 镜像）
├── openspec/                  规格与变更（specs + changes，OpenSpec 规格驱动开发）
└── todolist/                  任务清单与总览
```

## 文档导航

| 文档 | 内容 |
|------|------|
| [`CLAUDE.md`](./CLAUDE.md) | **仓库总纲**：技术栈基线、跨端契约、端口分配、代码规范红线、设计文档索引 |
| [`spring-cloud-alibaba/CLAUDE.md`](./spring-cloud-alibaba/CLAUDE.md) | 后端聚合层：模块清单、技术栈→模块映射、RESTful 规范 |
| [`vue-web-ui/CLAUDE.md`](./vue-web-ui/CLAUDE.md) | 前端：目录约定、组件规范、环境变量 |
| [`script/CLAUDE.md`](./script/CLAUDE.md) | 基础设施：docker-compose、SQL 初始化、凭据说明 |
| [`openspec/specs/`](./openspec/specs/) | 各能力域规格（Requirement），架构决策权威依据 |

> 每个模块/服务/包目录下都有一份 `CLAUDE.md`，AI 助手与开发者可逐级导航定位到任意功能实现。

## 许可

[MIT](./LICENSE)