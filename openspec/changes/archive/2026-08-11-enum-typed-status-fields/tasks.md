## 1. 公共枚举（common-core）

- [x] 1.1 新增 `com.xytang.system.enums.CommonStatus`（NORMAL("NORMAL","正常")/DISABLE("DISABLE","禁用")），`@EnumValue` 标注 code，含 getCode/getDesc；放 system 服务 enums 包而非 common-core（common-core 为纯 POJO 禁止 MyBatis 依赖，@EnumValue 来自 mybatis-plus-annotation）（模块：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/.../enums/`，验收：`mvn compile -pl spring-cloud-services/spring-cloud-system -am`）
- [x] 1.2 确认 MyBatis-Plus 通用枚举处理器已生效：检查 Nacos `03-nacos-config.sql` 中 mybatis-plus 配置与 `@EnumValue` 无需额外开关（验收：检索 `default-enum-type-handler`、`logic-delete-field` 配置项）

## 2. system 服务枚举与实体

- [x] 2.1 新增 `com.xytang.system.enums.UserStatus`（TO_BE_ACTIVATED/NORMAL/DISABLE/LOCK/DELETED，映射 `system_user.status`）（模块：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-system/.../enums/`）
- [x] 2.2 新增 `com.xytang.system.enums.MenuVisible`（SHOW("SHOW","显示")/HIDE("HIDE","隐藏")，映射 `system_menu.visible`）
- [x] 2.3 新增 `com.xytang.system.enums.AlertStatus`（ACTIVE/RECOVERED，映射 `system_monitor_alert.status`）
- [x] 2.4 `User` 实体：`status` 由 `Integer` → `UserStatus`；`deleted` 保持 `@TableLogic` 数字不变（模块：`spring-cloud-services/spring-cloud-system/.../entity/User.java`）
- [x] 2.5 `Role` 实体：`status` 由 `Integer` → `CommonStatus`；`deleted` 保持（`entity/Role.java`）
- [x] 2.6 `Menu` 实体：`visible` → `MenuVisible`、`status` → `CommonStatus`；`deleted` 保持（`entity/Menu.java`）
- [x] 2.7 `MonitorAlert` 实体：`status` → `AlertStatus`（`monitor/entity/MonitorAlert.java`）
- [x] 2.8 适配 system Service 层：状态比较/赋值改用枚举（`UserServiceImpl`/`RoleServiceImpl`/`MenuServiceImpl` 等状态判断处），验收：`mvn compile -pl spring-cloud-services/spring-cloud-system -am`

## 3. system 服务 VO 与枚举元数据

- [x] 3.1 `UserVO` 增加 `statusText`、`RoleVO` 增加 `statusText`、`MenuVO` 增加 `visibleText`/`statusText`、监控告警 VO 增加 `statusText`，Service 层以枚举 `getDesc()` 填充（模块：`spring-cloud-services/spring-cloud-system/.../vo/`）
- [x] 3.2 定义枚举元数据统一接口（如 `IEnumProvider`）与注册表，system 服务枚举注册（模块：`spring-cloud-common/.../enums/` 或 system `config/`）
- [x] 3.3 新增 `GET /api/system/enums` Controller + Service，返回 `[{type, code, label}]`（模块：`spring-cloud-services/spring-cloud-system/.../controller/`，验收：启动后 `curl http://127.0.0.1:8082/api/system/enums`）

## 4. auth 服务适配

- [x] 4.1 `AuthUser` 实体 `status` 字段类型同步适配（只读 `system_user`，映射为 `UserStatus` 或保持 String 承载 code，避免双份枚举定义；验收：`mvn compile -pl spring-cloud-auth -am`）

## 5. blog 服务枚举与实体

- [x] 5.1 新增 `com.xytang.blog.enums.ArticleStatus`（DRAFT/PENDING/PUBLISHED/REJECTED，映射 `blog_article.status`）（模块：`spring-cloud-services/spring-cloud-blog/.../enums/`）
- [x] 5.2 新增 `com.xytang.blog.enums.CommentStatus`（PENDING/APPROVED/REJECTED/DELETED，映射 PG `blog_comment.status`）
- [x] 5.3 新增 `com.xytang.blog.enums.SyncStatus`（PENDING/SUCCESS/FAILED，映射 `blog_es_sync_task.sync_status`）
- [x] 5.4 `Article` 实体：`status` → `ArticleStatus`；`deleted` 保持 `@TableLogic`（`entity/Article.java`）
- [x] 5.5 `Comment` 实体：`status` → `CommentStatus`；`deleted` 保持数字（`entity/Comment.java`）
- [x] 5.6 `EsSyncTask` 实体：`syncStatus` → `SyncStatus`（`entity/` 对应类）
- [x] 5.7 适配 blog Service 层状态判断/ES 同步补偿逻辑（状态枚举比较处），验收：`mvn compile -pl spring-cloud-services/spring-cloud-blog -am`

## 6. blog 服务 VO 与枚举元数据

- [x] 6.1 `ArticleVO` 增加 `statusText`、`CommentVO` 增加 `statusText`，Service 层以 `getDesc()` 填充（模块：`spring-cloud-services/spring-cloud-blog/.../vo/`）
- [x] 6.2 新增 `GET /api/blog/enums` Controller + Service，返回 blog 服务枚举 `[{type, code, label}]`（验收：启动后 `curl http://127.0.0.1:8093/api/blog/enums`）

## 7. 数据库迁移

- [x] 7.1 `script/sql/mysql/04-sca-system-tables.sql`：`system_user.status`、`system_role.status`、`system_menu.visible`、`system_menu.status`、`system_monitor_alert.status` 改 `VARCHAR(32)`，注释改为字符码取值，种子 INSERT 同步改码
- [x] 7.2 `script/sql/mysql/05-sca-blog-tables.sql`：`blog_article.status`、`blog_es_sync_task.sync_status` 改 `VARCHAR(32)`，注释与种子同步
- [x] 7.3 `script/sql/postgres/01-spring-cloud-blog.sql`：`blog_comment.status` 改 `VARCHAR(32)`，注释同步
- [x] 7.4 编写存量数据转换脚本：数字码 → 字符码（CASE WHEN 映射），供已初始化环境手动重放（`script/sql/mysql/`、`script/sql/postgres/` 新增迁移片段）
- [x] 7.5 核对并同步 `03-nacos-config.sql` 等配置快照（若枚举化影响逻辑删除/数据源配置，仅当配置变更时）

## 8. 前端适配

- [x] 8.1 `@sca/types`：`UserVO`/`RoleVO`/`MenuVO`/`ArticleVO`/`CommentVO` 等增加 `xxxText` 字段，`status`/`visible` 类型为字符串（模块：`vue-web-ui/packages/types`）
- [x] 8.2 `@sca/api`：新增枚举元数据请求（`fetchSystemEnums`/`fetchBlogEnums`），封装 `GET /api/system/enums`、`GET /api/blog/enums`（模块：`vue-web-ui/packages/api`）
- [x] 8.3 用户/角色/菜单管理页：状态列改用 `statusText` 渲染，筛选下拉框改用枚举元数据接口（模块：`vue-web-ui/src/views/...`）
- [x] 8.4 文章/评论管理页：状态列改用 `statusText`，筛选下拉框动态枚举（模块：`vue-web-ui/src/views/...`）
- [x] 8.5 移除前端硬编码状态映射常量（如 `statusMap`/`statusLabels`），验收：`pnpm typecheck`

## 9. 验证与收尾

- [x] 9.1 后端全量编译：`mvn clean install -DskipTests` 通过（含 checkstyle）
- [ ] 9.2 启动 system(8082)/blog(8093)，验证列表/详情接口返回 `status`（字符码）+ `statusText`（中文）
- [ ] 9.3 验证枚举元数据接口返回各类型 `[{type, code, label}]`
- [x] 9.4 前端 `pnpm typecheck && pnpm build` 通过
- [ ] 9.5 页面回归：用户/角色/菜单/文章/评论列表展示、状态筛选、详情页状态标签无硬编码残留