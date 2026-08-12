## Context

现状（grep 探查结果，基准提交 HEAD）：

| # | 类型 | 文件 | 行号 | 注解现状 | 缺项 |
|---|------|------|------|----------|------|
| 1 | Provider | UserRpcServiceImpl.java | 22 | `@DubboService(version = "1.0.0")` | 仅缺常量化（Change G 已补 version） |
| 2 | Provider | SocialRpcServiceImpl.java | 18 | `@DubboService` | 缺 version |
| 3 | Provider | NotificationRpcServiceImpl.java | 16 | `@DubboService` | 缺 version |
| 4 | Provider | ArticleStatsRpcServiceImpl.java | 18 | `@DubboService` | 缺 version |
| 5 | Consumer | StpInterfaceImpl.java | 40 | `@DubboReference(version = "1.0.0", check = false, timeout = 3000, retries = 0)` | 仅缺常量化（Change G 已补） |
| 6 | Consumer | AuthServiceImpl.java | 62 | `@DubboReference(version = "1.0.0", check = false, timeout = 3000, retries = 0)` | 仅缺常量化（Change G 已补） |
| 7 | Consumer | StatsServiceImpl.java | 47 | `@DubboReference(check = false, timeout = 3000)` | 缺 version + retries |
| 8 | Consumer | NotificationServiceImpl.java | 51 | `@DubboReference` | 缺全部四件套 |
| 9 | Consumer | FollowServiceImpl.java | 56 | `@DubboReference` | 缺全部四件套 |

关键约束：
- 后端红线：0 @Autowired / 0 throw new RuntimeException / 0 catch(Exception|Throwable) —— 本次仅改注解参数，不触及红线
- checkstyle 禁止 Magic Number（"1.0.0" 字符串虽非数字，但同类重复 20+ 处也应常量化）

## Goals / Non-Goals

**Goals:**
- 所有 @DubboService 均携带 `version = DubboConstant.V1`
- 所有 @DubboReference 均携带 `version, check=false, timeout=3000, retries` 四件套
- 消除全部 magic string "1.0.0" / "3000"，统一引用常量

**Non-Goals:**
- 不做接口版本升级（当前全线 1.0.0）
- 不拆分 DubboReference 的 group / mock / loadbalance 等高级配置
- 不引入 Dubbo 3.x 的新注解 API

## Decisions

### 决策 1：DubboConstant 放 common-core 而非 common-dubbo

- 备选：放 `spring-cloud-common-dubbo` 包内 —— 语义更贴合，但 common-dubbo 被所有含 Dubbo 的服务依赖，而 common-core 是更底层的公共模块（甚至不含 Dubbo 运行时依赖），常量纯 String/int，放 core 可被 satoken 等不含 Dubbo 的模块复用（StpInterfaceImpl 也需要引用）
- 结论：`com.xytang.common.core.constant.DubboConstant`，与 CommonConstants 同级，无 Dubbo 运行时依赖，纯静态常量

### 决策 2：全部 Consumer 统一 retries = 0

- 读接口（如 StatsServiceImpl.getArticleStats()）理论上可 retries=2，但当前 3 处缺参数的 Consumer 中 NotificationServiceImpl/FollowServiceImpl 为写/混合语义（notifyFollowed 是写，follow/unfollow 是写），统一 retries=0 最安全；未来按方法级细分重试策略时再单独覆盖
- StatsServiceImpl 虽为读查询，但为保持本次全局模板一致，暂 retries=0（可后续优化）

### 决策 3：check = false 全局强制

- 微服务独立启动场景（如单独启动 blog 调试写文章，system 未启动）下 check=true 会阻塞 Spring 容器刷新报 `IllegalStateException: No provider available`
- 与 Change G 模板（StpInterfaceImpl/AuthServiceImpl）对齐，全局统一 check=false

## Risks / Trade-offs

- **Provider/Consumer version 不一致风险**：本次修复后所有 Provider/Consumer 都引用同一常量，理论上一致；但需确认编译期所有含 Dubbo 的模块都重新编译，避免旧 class 文件带 "1.0.0" magic 与新常量字面量在 Nacos 注册时被认为"字符串相等但来源不同"—— 风险极低（Java 字符串常量池 intern 后等价），只需质量门禁重新编译所有模块即可
- **timeout 从默认 1000 → 3000 放大 3 倍**：极端慢查询场景会占用 Dubbo 线程池更久，但现有 3000 已是 Change G 既定模板，且无实际压测数据表明需要缩短，可接受
- **retries 从默认 2 → 0 关闭重试**：网络抖动瞬时失败不再自动重试，可能带来少量真实失败（可观测）；但相比写操作重复提交造成数据错乱，权衡后选择保守策略，符合"默认安全"原则

## Migration Plan

1. 新建 DubboConstant.java 常量类
2. 逐文件修复 9 处注解（4 Provider + 5 Consumer），其中 5 处为 Change G 已补但改为常量化，4 处为真正缺项补全
3. 质量门禁：mvn 编译 + checkstyle 全部含 Dubbo 的模块
4. 单测：mvn test 对应模块
5. Git 双提交 + 回写 issues-checklist C-P2-03 行
