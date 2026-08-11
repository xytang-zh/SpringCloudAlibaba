# stats-summary Specification

## Purpose
提供系统数据统计汇总能力：管理员可在一处获取用户数、在线数、新增文章数等运营指标，替代前端统计面板的 0 占位数据。
## Requirements
### Requirement: 数据统计汇总接口

系统 SHALL 提供 `GET /api/system/stats/summary` 接口，依据 `range` 参数（`today`/`7d`/`30d`）返回统计汇总，至少包含用户总数 `userCount`、当前在线用户数 `onlineCount`、统计周期内新增文章数 `newArticleCount`；接口 SHALL 仅具有 `system:user:manage` 权限点的用户可访问。

#### Scenario: 查询当天统计

- **WHEN** 管理员以 `range=today` 调用统计汇总接口
- **THEN** 返回用户总数、当前在线用户数与当天新增文章数三个字段

#### Scenario: 查询 7 天统计

- **WHEN** 管理员以 `range=7d` 调用统计汇总接口
- **THEN** 返回的 `newArticleCount` 为近 7 天新增文章数

#### Scenario: 无权限访问被拒

- **WHEN** 不具备 `system:user:manage` 权限的用户调用统计汇总接口
- **THEN** 返回 HTTP 403（业务码 2xxx），不返回任何统计数据

### Requirement: 统计页面接入真实数据

系统 SHALL 使前端统计页面展示真实统计数值，不再以 0 占位；页面 SHALL 依据时间范围切换重查统计接口并刷新数值。

#### Scenario: 页面展示真实统计

- **WHEN** 管理员打开统计页面并选择时间范围
- **THEN** 页面展示该范围真实的用户数、在线数与新增文章数，且随范围切换刷新

