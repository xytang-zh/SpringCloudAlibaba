# Proposal: 拍平 spring-cloud-blog 包结构

## Why

`spring-cloud-blog` 是 article + comment 合并后并迁入私信/关注模块的聚合服务，但代码仍按业务子域拆包（`com.xytang.blog.article` / `chat` / `comment` / `social`），叠加技术分层后包路径过深（如 `blog.article.service.impl.ArticleServiceImpl`）。同属一个博客业务域，子域层与 `spring-cloud-system` 服务的技术分层风格不一致，学习者阅读与导航成本高。本变更将四个业务子域目录拍平，直接按技术分层组织，统一服务内代码风格。

## What Changes

- **BREAKING（结构性）**：删除 `com.xytang.blog` 下的 `article` / `chat` / `comment` / `social` 四个子包目录，全部 89 个 Java 类平铺至 `com.xytang.blog` 顶级包下的技术分层目录（`config` / `controller` / `service`(+`impl`) / `mapper` / `entity` / `dto` / `vo` / `es` / `job` / `rpc` / `ws` / `exception`），与 `spring-cloud-system` 服务结构对齐
- **BREAKING（重命名）**：解决平铺后的同名类冲突，重命名 4 个类：
  - `EsIndexInitializer` → `ArticleEsIndexInitializer`（article 侧）/ `CommentEsIndexInitializer`（comment 侧）
  - `EsSyncTask` → `ArticleEsSyncTask`（article 侧）/ `CommentEsSyncTask`（comment 侧）
- 同步更新全部 `import` 引用（约 244 处 / 91 文件）、MyBatis mapper XML 的 `namespace` 与 `resultType`、`@Component` Bean 名保持一致不影响装配
- 同步更新 `spring-cloud-blog/CLAUDE.md` 中包结构相关描述
- 同步更新 OpenSpec 主 spec：`blog-service-consolidation`、`chat-migration` 中关于子包结构的描述

## Capabilities

### New Capabilities

无（纯结构重构，不引入新能力）。

### Modified Capabilities

- `blog-service-consolidation`: 调整「博客服务模块结构」Requirement——`com.xytang.blog` 不再按 `article` / `comment` 子包承载代码，改为按技术分层（controller/service/mapper/entity/dto/vo/es/job 等）平铺
- `chat-migration`: 调整迁移目标包描述——私信模块不再要求存在 `com.xytang.blog.chat` 包，chat 相关类（ChatController/ChatService/ChatConversation 等）平铺于 `com.xytang.blog` 顶级包的技术分层下

## Impact

- **后端代码**：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog/src/main/java/com/xytang/blog/**`（全部 89 个 Java 文件包路径与 import 变更）
- **MyBatis XML**：`spring-cloud-blog/src/main/resources/mapper/ArticleMapper.xml`（namespace / resultType 全限定类名变更）
- **文档**：`spring-cloud-blog/CLAUDE.md`；OpenSpec 主 spec `blog-service-consolidation`、`chat-migration`
- **无影响**：运行时行为、数据库表结构、API 路径、Nacos 配置、Dubbo 契约、前端契约均不变化（纯 Java 包路径重构）

## Non-goals

- 不合并或删减任何业务类（`EsSyncTask` 虽然共用同一张表，但保留两个类的重命名，不进行实体归并）
- 不改变双数据源归属（MySQL `@DS("master")` 与 PostgreSQL `@DS("comment")` 的注解维持原样）
- 不调整 `spring-cloud-system` 服务的包结构
- 不引入 `@Alias`、不改变 MyBatis 映射方式