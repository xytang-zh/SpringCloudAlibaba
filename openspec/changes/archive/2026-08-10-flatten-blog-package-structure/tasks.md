# Tasks: 拍平 spring-cloud-blog 包结构

> 模块路径基准：`spring-cloud-alibaba/spring-cloud-services/spring-cloud-blog`
> 所有搬移使用 `git mv`（保留 rename 检测），仅改 `package` 声明/类名，类内注解与逻辑原样保留。

## 1. 同名类重命名

- [x] 1.1 重命名 `src/main/java/com/xytang/blog/article/es/EsIndexInitializer.java` → `es/ArticleEsIndexInitializer.java`（类名改 `ArticleEsIndexInitializer`，`@Component("articleEsIndexInitializer")` 保持，内部 `ArticleEsSyncService` 引用不变）
- [x] 1.2 重命名 `src/main/java/com/xytang/blog/comment/es/EsIndexInitializer.java` → `es/CommentEsIndexInitializer.java`（类名改 `CommentEsIndexInitializer`，`@Component("commentEsIndexInitializer")` 保持）
- [x] 1.3 重命名 `src/main/java/com/xytang/blog/article/entity/EsSyncTask.java` → `entity/ArticleEsSyncTask.java`（类名改 `ArticleEsSyncTask`，`@TableName("blog_es_sync_task")` 保持）
- [x] 1.4 重命名 `src/main/java/com/xytang/blog/comment/entity/EsSyncTask.java` → `entity/CommentEsSyncTask.java`（类名改 `CommentEsSyncTask`）
- [x] 1.5 重命名 `src/main/java/com/xytang/blog/article/mapper/EsSyncTaskMapper.java` → `mapper/ArticleEsSyncTaskMapper.java`（接口名与泛型、返回类型改 `ArticleEsSyncTask`）

## 2. 文件搬移与 package 声明更新

- [x] 2.1 在 `com/xytang/blog` 下确认/创建目标技术分层目录：`controller/ service/ service/impl/ mapper/ entity/ dto/ vo/ es/ job/ rpc/ ws/ exception/`（`config/` 已存在）
- [x] 2.2 搬移 `article/` 子包全部 44 个文件至目标分层目录，逐个更新 `package` 声明（如 `com.xytang.blog.article.controller` → `com.xytang.blog.controller`），删除空的 `article/` 目录
- [x] 2.3 搬移 `comment/` 子包全部 19 个文件至目标分层目录，更新 `package` 声明，删除空的 `comment/` 目录
- [x] 2.4 搬移 `chat/` 子包全部 12 个文件至目标分层目录，更新 `package` 声明，删除空的 `chat/` 目录
- [x] 2.5 搬移 `social/` 子包全部 13 个文件至目标分层目录，更新 `package` 声明，删除空的 `social/` 目录

## 3. 引用同步

- [x] 3.1 更新引用 `EsIndexInitializer` 的 import 与类型引用：原 article 侧文件改用 `ArticleEsIndexInitializer`，comment 侧改用 `CommentEsIndexInitializer`（grep `EsIndexInitializer` 定位）
- [x] 3.2 更新引用 `EsSyncTask` 的 import/泛型：article 侧改用 `ArticleEsSyncTask`，comment 侧改用 `CommentEsSyncTask`（含 `CommentEsSyncTaskMapper` 泛型）
- [x] 3.3 更新引用 `EsSyncTaskMapper` 的 import 与类型：改用 `ArticleEsSyncTaskMapper`
- [x] 3.4 批量替换全部 `import com.xytang.blog.{article|chat|comment|social}.` 为对应分层包（`com.xytang.blog.controller.`/`service.`/`mapper.`/`entity.`/`dto.`/`vo.`/`es.`/`job.`/`rpc.`/`ws.`/`exception.`）
- [x] 3.5 更新 `src/main/resources/mapper/ArticleMapper.xml`：`namespace="com.xytang.blog.article.mapper.ArticleMapper"` → `com.xytang.blog.mapper.ArticleMapper`；`resultType="com.xytang.blog.article.vo.ArticleVO"` → `com.xytang.blog.vo.ArticleVO`

## 4. 编译与规范验证

- [x] 4.1 编译验证：`mvn -pl spring-cloud-services/spring-cloud-blog -am compile -DskipTests` 通过
- [x] 4.2 残留检查：grep `com\.xytang\.blog\.(article|chat|comment|social)` 无命中（`target/` 除外）
- [x] 4.3 checkstyle：`mvn -pl spring-cloud-services/spring-cloud-blog checkstyle:check` 通过

## 5. 文档与 spec 同步

- [x] 5.1 更新 `spring-cloud-blog/CLAUDE.md`：包结构描述由子域拆分改为技术分层平铺
- [x] 5.2 执行 `/opsx:sync` 将 `blog-service-consolidation`、`chat-migration` 两个 delta spec 合并回主 spec