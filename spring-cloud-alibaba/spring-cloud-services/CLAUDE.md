# CLAUDE.md — spring-cloud-services 业务服务聚合

> 本文档面向 AI 编码助手，用于在 `spring-cloud-services/` 目录下（或任意子服务下）工作时提供模块约束、技术栈版本、服务职责与开发规范。
> 工作前**必须**先读取父目录的 [`spring-cloud-alibaba/CLAUDE.md`](../CLAUDE.md) 与仓库根 [`sca-fullstack-lab/CLAUDE.md`](../../CLAUDE.md) 了解全局规范。

---

## 1. 聚合模块定位

`spring-cloud-services` 是 **2 个业务微服务** 的 **Maven 聚合 POM**，本身不含代码，只通过 `<modules>` 声明子服务。其中 `spring-cloud-blog` 为博客业务域服务（由原 `spring-cloud-article` + `spring-cloud-comment` 合并，并迁入私信模块），`spring-cloud-system` 为平台能力服务（RBAC/文件/监控/通知）。

| 维度 | 值 |
|------|-----|
| 父 POM | `com.xytang:spring-cloud-alibaba:1.0-SNAPSHOT` |
| 当前 artifactId | `spring-cloud-services` |
| packaging | `pom` |
| 子服务数量 | 2 |
| 顶级包前缀 | `com.xytang.{服务名}` |

### 1.1 存储布局（各数据库职责）

各业务服务的数据库按"专库专用"原则分配，与 `script/docker/docker-compose.yml` 及 Nacos 配置一致；blog 服务通过 dynamic-datasource 双数据源访问 MySQL + PostgreSQL：

| 数据 | 存储 | 归属服务 |
|------|------|---------|
| 文章 / 互动 / 关注 / 消息 / 私信 | MySQL `spring-cloud-blog`（blog master 数据源） | spring-cloud-blog |
| 评论（含二级回复 / 审核状态） | PostgreSQL `spring-cloud-blog`（blog comment 数据源，`@DS("comment")`） | spring-cloud-blog |
| 操作日志 / 行为埋点 | MongoDB `spring-cloud-common`（日志就近写入、跨服务共享） | auth / system |
| 文章草稿箱 / 浏览历史 | MongoDB `spring-cloud-blog` | spring-cloud-blog |

> ES 全文检索（文章索引 blog_article + 评论索引 blog_comment）与 XXL-JOB 调度（ES 增量同步/阅读量回写/评论数回写/日志归档）由 blog 服务承载（执行器 `blog` 10011）。
> 建库/建表/种子由 docker-initdb 统一管理（`script/sql/`），各服务已停用 Flyway。

---

## 2. 子服务清单（2 个）

| # | 服务 | 端口 | 类型 | 顶级包 | 启动类                              |
|---|------|------|------|--------|----------------------------------|
| 1 | `spring-cloud-system` | 8082 | 业务 | `com.xytang.system` | `SpringCloudSystemApplication`   |
| 2 | `spring-cloud-blog` | 8093 | 业务 | `com.xytang.blog` | `SpringCloudBlogApplication`    |

> Dubbo 端口：system 20882、blog 20893。XXL-JOB 执行器端口：system 10000、blog 10011。WebSocket：system `/ws/monitor`、blog `/ws/chat`。

---

## 3. 标准服务模块结构

每个业务服务**必须**遵循以下结构：

```
spring-cloud-{服务名}/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/xytang/{服务名}/
    │   │   ├── SpringCloud{服务名}Application.java       启动类
    │   │   ├── config/                              配置类
    │   │   ├── controller/                          Controller（RESTful API）
    │   │   ├── service/                              Service 接口
    │   │   │   └── impl/                            Service 实现
    │   │   ├── mapper/                              MyBatis Mapper 接口
    │   │   ├── entity/                              数据库实体
    │   │   ├── dto/                                  DTO（入参）
    │   │   │   ├── {Biz}CreateDTO.java
    │   │   │   ├── {Biz}UpdateDTO.java
    │   │   │   └── {Biz}PageQuery.java              分页查询入参
    │   │   ├── vo/                                   VO（出参）
    │   │   │   ├── {Biz}VO.java
    │   │   │   └── {Biz}DetailVO.java
    │   │   ├── enums/                                枚举
    │   │   ├── exception/                           业务异常
    │   │   ├── rpc/                                  Dubbo Provider（如有）
    │   │   │   └── {Biz}RpcProvider.java
    │   │   └── constant/                            常量
    │   └── resources/
    │       ├── application.yml
    │       ├── application-dev.yml
    │       ├── application-prod.yml
    │       ├── bootstrap.yml                         Nacos 引导
    │       ├── mapper/                                MyBatis XML
    │       │   └── {Biz}Mapper.xml
    │       └── i18n/                                  国际化
    │       （无 db/migration/：建表由 docker-initdb 统一管理，服务已停用 Flyway）
    │           └── V1.0.0__init_{service}_tables.sql
    └── test/
        └── java/com/xytang/{服务名}/
            ├── SpringCloud{服务名}ApplicationTests.java
            └── {Biz}ServiceTest.java
```

## 4. 各服务详细说明

### 4.1 spring-cloud-system（系统管理服务）

#### 4.1.1 服务定位

系统管理服务，按个人博客需求文档已**裁剪为 RBAC 核心**：用户/角色/菜单/权限，为博客 USER/AUTHOR/ADMIN 三角色提供数据支撑。其他服务通过 Dubbo 调它的接口。

> ⚠️ 部门/岗位/字典/参数/通知等企业级模块**已移出职责边界**，不再作为本服务核心功能（代码裁剪由后续变更承接）。

#### 4.1.2 核心功能（RBAC 核心）

| 模块 | 功能点 |
|------|--------|
| 用户模块 | 用户 CRUD、重置密码、启用禁用、分配角色（USER/AUTHOR/ADMIN） |
| 角色模块 | 角色 CRUD、菜单分配、权限标识 |
| 菜单模块 | 菜单树 CRUD、按钮权限标识、路由元数据、缓存策略 |
| 权限模块 | 权限标识管理、角色-权限关联、数据权限（MyBatis-Plus 拦截器 + `@DataScope`） |

#### 4.1.3 技术栈

- Spring Boot 3.5
- MyBatis-Plus 3.5.9（含分页、多租户、数据权限拦截器）
- dynamic-datasource 4.3.1（主库 MySQL，备 KingbaseES/DM）
- Caffeine + Redis（多级缓存字典数据）
- Dubbo 3.3（对外暴露 `UserService`、`DeptService` 等 RPC 接口）
- EasyExcel（用户导入导出）

#### 4.1.4 关键接口（RESTful）

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/system/users` | 用户分页 |
| GET | `/system/users/{id}` | 用户详情 |
| POST | `/system/users` | 新增用户 |
| PUT | `/system/users/{id}` | 修改用户 |
| PATCH | `/system/users/{id}/password` | 重置密码 |
| PATCH | `/system/users/{id}/status` | 启用/禁用 |
| POST | `/system/users/import` | 导入 Excel |
| GET | `/system/users/export` | 导出 Excel |
| GET | `/system/roles` | 角色分页 |
| GET | `/system/menus/tree` | 菜单树 |
| GET | `/system/menus/routes` | 前端动态路由 |
| GET | `/system/depts/tree` | 部门树 |
| GET | `/system/dicts/data/{type}` | 按类型查字典数据 |
| GET | `/system/notices` | 通知分页 |
| PATCH | `/system/notices/{id}/read` | 标记已读 |

#### 4.1.5 数据模型

```
sys_user, sys_role, sys_menu, sys_dept, sys_post,
sys_user_role, sys_role_menu, sys_role_dept, sys_user_post,
sys_dict_type, sys_dict_data, sys_config, sys_notice, sys_notice_read
```

---

### 4.2 spring-cloud-blog（博客业务域服务）

#### 4.2.1 服务定位

博客业务域服务：由原 `spring-cloud-article`（文章域）+ `spring-cloud-comment`（评论域）合并，并迁入 system 的私信模块。承载文章/分类/标签/互动（MySQL）、评论/审核/敏感词（PostgreSQL）、私信 WebSocket（MySQL）、全文检索（ES 双索引）与定时任务（XXL-JOB）。

#### 4.2.2 核心功能

| 模块 | 功能 |
|------|------|
| 文章模块 | 发布/编辑/删除、草稿（MongoDB）/待审核/已发布/已驳回状态流转、slug 唯一标识、置顶、封面图 |
| 分类/标签模块 | 分类/标签 CRUD、排序、URL 别名、文章-标签关联 |
| Markdown 模块 | Markdown→HTML 渲染（commonmark-java）、XSS 过滤（Jsoup） |
| 互动模块 | 点赞/取消（幂等）、收藏/取消、阅读量计数（Redis 计数 + 定时回写） |
| 评论模块 | 发表评论/二级回复（PG）、审核状态机（PENDING→APPROVED/REJECTED）、敏感词过滤、评论点赞、IP/UA 反垃圾 |
| 私信模块 | 会话/消息管理、关注规则校验、未读数、WebSocket `/ws/chat` 实时推送 + 游标增量兜底 |
| 全文检索 | 文章索引 `blog_article` + 评论索引 `blog_comment`，增量同步 + 定时补偿 |

#### 4.2.3 技术栈

- dynamic-datasource 4.3.1 双数据源：`master`=MySQL `spring-cloud-blog`（文章/互动/关注/消息/私信）、`comment`=PostgreSQL `spring-cloud-blog`（评论，评论 Mapper `@DS("comment")`）
- 建表由 docker-initdb 统一管理（`script/sql/`），本服务不含 db/migration 目录、不使用 Flyway（`BlogFlywayConfig` 已移除）
- Redis：点赞去重 Set、阅读量计数、评论数计数（跨库一致性，评论审核通过 INCR + 定时回写 MySQL）
- MongoDB（`spring-cloud-common-mongo`）：文章草稿箱
- Dubbo 3.3（consumer 调 system：`NotificationRpcService`/`UserRpcService`/`SocialRpcService`，不再暴露 provider）
- Sa-Token 1.44.0（`@SaCheckLogin` / 角色校验）

#### 4.2.4 关键接口（RESTful）

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/articles` | 文章分页（?page=&size=&sort=time\|hot） |
| GET | `/articles/{id}` | 文章详情（Markdown 原文 + HTML，阅读量 +1） |
| POST | `/articles` | 创建文章（AUTHOR/ADMIN 直接发布，USER 进 AUDIT） |
| PUT/DELETE | `/articles/{id}` | 更新/删除文章（仅作者） |
| POST | `/articles/{id}/like`、`/favorite` | 点赞/收藏（幂等） |
| GET | `/articles/{articleId}/comments` | 评论分页（游客可读，RESTful 子资源规避详情路径冲突） |
| POST | `/comments`、`/comments/{id}/reply` | 发表评论/回复（需登录） |
| POST | `/comments/{id}/audit` | 评论审核（管理员） |
| GET/POST | `/chats/conversations`、`/chats/messages` | 私信会话/消息（`/api/blog/chats/**`） |
| POST | `/comments/es-sync`、`/articles/es-sync` | 手动全量同步 ES 索引 |

#### 4.2.5 数据模型

```
MySQL t_article, t_category, t_tag, t_article_tag, t_like_record, t_favorite, t_chat_conversation, t_chat_message
PostgreSQL t_comment（parent_id 一级评论、reply_to_id 被回复评论、status PENDING/APPROVED/REJECTED/DELETED）
```

---

## 5. 服务间通信规范

### 5.1 同步调用（Dubbo）

| 场景 | 调用方 | 被调方 | 方法 |
|------|--------|--------|------|
| 评论/点赞/关注通知 | blog | system | `NotificationRpcService.notify` |
| 用户角色/权限 | 各服务 | system | `UserRpcService.getRoleCodes/getPermissionCodes` |
| 私信关注校验/用户简要信息 | blog | system | `SocialRpcService.isFollowing/getBriefByIds` |

> article↔comment 双向 RPC（`ArticleRpcService`/`CommentRpcService`）已随服务合并删除，评论数改走 Redis 计数。

> Dubbo 接口定义在 `spring-cloud-common-dubbo` 模块（`com.xytang.common.dubbo`），由被调方实现 `*RpcProvider` 并用 `@DubboService` 暴露，调用方用 `@DubboReference` 注入。

---

## 6. RESTful API 强制规范（所有服务必须遵守）

### 6.1 URI 设计

- 资源名**必须**用复数名词、全小写、短横线分隔：`/system/users`、`/workflow/instances`
- 业务动作（非 CRUD）使用动词子资源：`POST /system/users/{id}/disable`、`POST /workflow/tasks/{id}/approve`
- **禁止**把动词放在路径里：`/getUser`、`/createOrder`、`/deleteUserById`

### 6.2 HTTP 方法语义

| 方法 | 语义 | 是否幂等 | 示例 |
|------|------|----------|------|
| GET | 查询 | ✅ | `GET /system/users/{id}` |
| POST | 新增 | ❌ | `POST /system/users` |
| PUT | 全量更新 | ✅ | `PUT /system/users/{id}` |
| PATCH | 部分更新 | ✅ | `PATCH /system/users/{id}/password` |
| DELETE | 删除 | ✅ | `DELETE /system/users/{id}` |

> **禁止**用 GET 执行写操作。**禁止**用 POST 同时承担新增和更新。

### 6.3 统一响应格式

```json
{
  "code": 200,
  "message": "success",
  "data": { ... },
  "timestamp": 1722470400000,
  "traceId": "a1b2c3d4e5f6g7h8"
}
```

`code` 为业务状态码：200 成功 / 1xxxx 参数 / 2xxxx 用户权限 / 3xxxx 业务 / 4xxxx 第三方 / 5xxxx 系统。

### 6.4 分页规范

入参：
```
GET /system/users?page=1&size=10&orderBy=createTime DESC&keyword=admin
```

出参（`PageResult<T>`）：
```json
{
  "code": 200,
  "data": {
    "records": [...],
    "total": 100,
    "page": 1,
    "size": 10,
    "pages": 10,
    "hasPrevious": false,
    "hasNext": true
  }
}
```

### 6.5 状态码使用

- **禁止**用 200 返回业务错误（如"用户名已存在"），必须返回对应 HTTP 状态码（409 Conflict）
- 异常**必须**由 `GlobalExceptionHandler` 统一捕获
- 业务异常类**必须**继承 `BusinessException`

### 6.6 接口文档

- 所有 Controller **必须**使用 `@Tag`、`@Operation` 注解
- 所有 DTO/VO 字段**必须**使用 `@Schema` 注解描述
- 文档地址：`http://localhost:8080/doc.html`（Gateway 聚合）

---

## 7. 数据库规范

### 7.1 命名规范

| 类型 | 前缀 | 示例 |
|------|------|------|
| 系统表 | `sys_` | `sys_user`、`sys_role` |
| 业务表 | `biz_` | `biz_leave`、`biz_expense` |
| 工作流表 | `flow_` | `flow_definition` |
| AI 表 | `ai_` | `ai_knowledge_base` |
| 分表后缀 | `_YYYYMM` | `biz_operation_log_202501` |

字段命名：
- 主键：`id`（雪花 ID）
- 外键：`{表名}_id`，如 `user_id`
- 时间字段：`create_time`、`update_time`、`delete_time`
- 操作人：`create_by`、`update_by`
- 软删除：`del_flag`（0=未删，1=已删）
- 状态：`status`（用 `TINYINT`）
- 排序：`sort`（INT）

### 7.2 字段类型规范

| Java 类型 | 数据库类型 | 说明 |
|-----------|-----------|------|
| Long | `BIGINT` | 主键、外键 |
| String | `VARCHAR(n)` | 短文本 |
| String | `TEXT` / `CLOB` | 长文本 |
| LocalDateTime | `DATETIME` | MySQL |
| LocalDateTime | `TIMESTAMP` | PG/KingbaseES/DM（标准 SQL） |
| Integer | `INT` | 数值 |
| Boolean | `TINYINT` / `SMALLINT` | 0/1 |
| BigDecimal | `DECIMAL(p, s)` | 金额（**禁止**用 DOUBLE/FLOAT） |

### 7.3 SQL 兼容性（多数据库）

**必须**用标准 SQL，避免 MySQL 私有函数：

| 场景 | ❌ MySQL 私有 | ✅ 通用写法 |
|------|---------------|-------------|
| 判空 | `IFNULL(a, b)` | `COALESCE(a, b)` |
| 字符串拼接 | `CONCAT(a, b)` | `a || b` |
| 日期格式化 | `DATE_FORMAT(t, '%Y-%m-%d')` | `TO_CHAR(t, 'YYYY-MM-DD')` |
| 当前时间 | `NOW()` | `CURRENT_TIMESTAMP` |
| 自增主键 | `AUTO_INCREMENT` | 用雪花 ID |
| 布尔 | `TINYINT(1)` | `SMALLINT` + 0/1 |

### 7.4 索引规范

- 主键**必须**有索引（默认）
- 外键**必须**建索引
- 唯一约束字段**必须**建唯一索引
- 组合索引字段顺序：**高选择性在前**，**等值在前，范围在后**
- 单表索引数**建议** ≤ 5
- **禁止**在大字段（TEXT/BLOB）上建索引

### 7.5 分库分表

需要分表的表：

| 表 | 分表策略 | 理由 |
|----|----------|------|
| `biz_operation_log` | 按月分表 `biz_operation_log_YYYYMM` | 写多查少 |
| `biz_login_log` | 按月分表 | 同上 |
| `biz_ai_message` | 按月分表 | AI 对话量大 |

集成方式：Apache ShardingSphere 5.5.2 JDBC 模式。

---

## 8. 必须遵守的开发规范

### 8.1 编码规范（阿里巴巴 Java 开发规范 + 项目强制）

1. **必须**遵循阿里巴巴 Java 开发规范（泰山版）
2. **强制规则由 `spring-cloud-alibaba/src/checkstyle.xml` 落实**，绑定到 Maven `validate` 阶段
3. 缩进 4 空格，行宽 ≤ 120 字符
4. **禁止**用 `@Autowired` 字段注入，必须用 `@RequiredArgsConstructor` 构造器注入
5. **禁止**用 `System.out.println` / `e.printStackTrace()`，必须用 `@Slf4j`
6. **禁止**在 Controller 写业务逻辑
7. **禁止**在 Service 直接操作 `HttpServletRequest`
8. **禁止**在 Service 直接拼接 SQL
9. **必须**用 `@Transactional` 标注事务方法（Service 层）
10. 跨库事务**必须**用 `@DSTransactional` 或 `@GlobalTransactional`
11. **禁止**用 `new Thread(...)` / `Executors.newCachedThreadPool()`
12. **禁止**用 `synchronized` 跨 JVM 同步
13. **if/else/for/while 必须加大括号**，即使只有一句

### 8.2 异常处理规范

1. 业务异常**必须**继承 `BusinessException`
2. **禁止**用 `try-catch` 吞掉异常
3. **禁止**用 `throw new RuntimeException("xxx")`
4. **禁止** catch `Exception`/`Throwable`（必须精确捕获）
5. 边界校验**必须**用 `@Validated` + Hibernate Validator

### 8.3 缓存规范

1. 缓存 Key**必须**以 `spring-cloud:{service}:{biz}:{id}` 格式
2. 缓存 TTL**必须**加 ±10% 随机数
3. 热点数据**必须**用 `@LayeredCache` 多级缓存
4. 缓存穿透用空值缓存或布隆过滤器

### 8.4 安全规范

1. **禁止**在日志中打印密码、Token、身份证号
2. SQL **必须**参数化查询
3. 用户输入**必须**经过 XSS 过滤
4. 接口**必须**加 `@SaCheckPermission` 或 `@SaCheckRole`
5. 敏感字段**必须**加密
6. 密码哈希**必须**用 Argon2id

### 8.5 测试规范

- **必须**写单元测试：`ServiceTest` 覆盖率 ≥ 70%
- **必须**写 Controller 集成测试：用 `MockMvc` + `@WebMvcTest`
- 公共测试基类在 `spring-cloud-common-test`（**已废弃**，落地时重新规划）

---

## 9. 配置文件规范

### 9.1 bootstrap.yml 模板

```yaml
spring:
  application:
    name: spring-cloud-{服务名}
  profiles:
    active: ${SPRING_PROFILES_ACTIVE:dev}
  cloud:
    nacos:
      discovery:
        server-addr: ${NACOS_ADDR:127.0.0.1:8848}
        namespace: ${NACOS_NAMESPACE:public}
      config:
        server-addr: ${NACOS_ADDR:127.0.0.1:8848}
        file-extension: yaml
        shared-configs:
          - data-id: spring-cloud-shared.yaml
            refresh: true
```

### 9.2 application.yml 模板

```yaml
server:
  port: 808X

management:
  endpoints:
    web:
      exposure:
        include: health,info,prometheus,metrics
  metrics:
    tags:
      application: ${spring.application.name}
```

### 9.3 业务配置（Nacos）

业务配置（数据库连接、Redis、限流规则）**必须**在 Nacos，**禁止**写死在 application.yml。

---

## 10. 红线（违反即拒绝）

1. ❌ 在子服务 POM 中覆盖父 POM 的依赖版本
2. ❌ Controller 直接操作 DB（必须经 Service → Mapper）
3. ❌ 非 RESTful API（如 `POST /api/getUser?id=1`）
4. ❌ 用 GET 执行写操作
5. ❌ 在日志/响应中泄露密码、Token、身份证号
6. ❌ 用 `System.out.println` / `e.printStackTrace()`
7. ❌ 用 `throw new RuntimeException(...)` 而非 BusinessException
8. ❌ 用 `catch (Exception e)` 而非具体异常类型
9. ❌ 在 Service 直接 `new Thread(...)` / `Executors.newXxx()`
10. ❌ SQL 字符串拼接（SQL 注入风险）
11. ❌ 用 MySQL 私有函数（必须用标准 SQL 适配多库）
12. ❌ 用 `@Autowired` 字段注入（必须用构造器注入）
13. ❌ `if`/`else`/`for`/`while` 不加大括号
14. ❌ 业务配置硬编码（必须放 Nacos）
15. ❌ 接口未加 `@SaCheckPermission`/`@SaCheckRole`
16. ❌ Controller 不加 `@Tag` / `@Operation` 注解

---

## 11. 子服务 CLAUDE.md 索引

每个子服务目录下都有独立的 `CLAUDE.md`，包含定位、核心功能、技术栈、关键接口与红线：

| # | 服务 | 文档 |
|---|------|------|
| 1 | spring-cloud-system | [CLAUDE.md](./spring-cloud-system/CLAUDE.md) |
| 2 | spring-cloud-blog | [CLAUDE.md](./spring-cloud-blog/CLAUDE.md) |

---

## 12. 技术栈 → 模块映射表

| 技术栈 | 归属模块 |
|--------|---------|
| 统一响应 R<T> / BusinessException / 事件基类 | spring-cloud-common-core |
| 全局异常 / TraceId / R 包装 / Argon2id / 操作日志 / springdoc+Knife4j | spring-cloud-common-web |
| MyBatis-Plus / 分页 / 数据权限 / dynamic-datasource | spring-cloud-common-mybatis |
| Redis / RedisTemplate / Redisson 分布式锁 / Caffeine 多级缓存 | spring-cloud-common-redis |
| Sa-Token 登录鉴权 / StpInterface | spring-cloud-common-satoken |
| Dubbo RPC 契约（article↔comment） | spring-cloud-common-dubbo |
| Spring Cloud Gateway / 路由 / CORS / Sentinel 限流 | spring-cloud-gateway |
| Sa-Token 登录 / 注册 / 验证码 | spring-cloud-auth |
| MyBatis-Plus / RBAC 用户角色菜单 / 文件 / 监控 | spring-cloud-system |
| 文章 / 分类 / 标签 / Markdown / 点赞收藏 / 私信（MySQL） | spring-cloud-blog |
| 评论 / 审核 / 敏感词（PostgreSQL） | spring-cloud-blog |
