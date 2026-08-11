# frontend-visual-design Specification

## Purpose
定义前端统一的视觉设计系统：设计 token、Naive UI 主题定制、xicons 图标使用规范、通用组件视觉基线与各页面视觉一致性要求，作为全站页面美化与后续开发必须遵守的视觉行为契约。
## Requirements
### Requirement: 设计 token 体系

系统 SHALL 提供一套全局设计 token，统一色板（主色/成功/警告/错误/中性色）、字体字号、间距、圆角、阴影与层级，供所有页面与组件引用；页面 SHALL 禁止使用散落硬编码的颜色、间距与圆角值，必须引用 token 或基于 token 的语义变量。

#### Scenario: 品牌主色统一

- **WHEN** 开发者在任意页面使用主色（按钮、链接、选中态、图标）
- **THEN** 该颜色解析为统一的主色 token，全局修改主色 token 后所有页面联动生效

#### Scenario: 间距与圆角规范

- **WHEN** 页面为卡片、列表、表单设置间距或圆角
- **THEN** 间距取自间距 token 刻度（4px 基准），圆角取自圆角 token（小/中/大），禁止随意写裸数值

### Requirement: Naive UI 主题定制

系统 SHALL 通过 `themeOverrides` 统一定制 Naive UI 组件主题，使组件库所有组件（按钮、输入框、卡片、菜单、表格、表单、弹窗等）的视觉风格与设计 token 一致；主题覆盖 SHALL 收敛在单一共享模块中，页面 SHALL 不重复覆盖组件主题。

#### Scenario: 组件风格全局一致

- **WHEN** 不同页面渲染同一类 Naive UI 组件（如 `n-button`、`n-card`）
- **THEN** 组件呈现一致的圆角、主色、hover 态与边框样式，无需页面级重复配置

#### Scenario: 主题变更单点生效

- **WHEN** 调整主题覆盖模块中的主色或圆角
- **THEN** 全站所有 Naive UI 组件视觉同步更新，页面代码无需改动

### Requirement: xicons 图标统一

系统 SHALL 统一使用 xicons 图标库（`@vicons/*`）作为唯一图标来源；所有图标 SHALL 通过统一的图标导出/映射模块（`icon-map.ts`）引用，页面与组件 SHALL 禁止直接散落 import 图标用于菜单/导航场景，不同图标集 SHALL 在文档中约定并保持同页风格一致。

#### Scenario: 菜单图标统一映射

- **WHEN** 渲染菜单或导航项需要图标
- **THEN** 通过统一的图标映射模块按 key 取图标，key 与菜单数据一一对应，图标风格来自同一 xicons 图标集

#### Scenario: 页面内图标来源一致

- **WHEN** 单个页面内使用多个图标
- **THEN** 图标均来自 xicons 生态，且同一页面不混用风格差异过大的多套图标集

### Requirement: 通用组件视觉基线

系统 SHALL 为通用组件（顶栏、侧边菜单、文章卡片、评论面板、分页、空态、骨架屏）提供一致的视觉基线：背景、边框、圆角、阴影、hover 反馈与间距遵循设计 token；同类组件在不同页面呈现一致的外观与交互反馈。

#### Scenario: 卡片视觉统一

- **WHEN** 首页文章卡片与个人主页列表卡片同屏或跨页比较
- **THEN** 卡片采用一致的圆角、边框色、阴影与 hover 提升效果

#### Scenario: 空态与骨架屏统一

- **WHEN** 页面无数据或数据加载中
- **THEN** 使用统一的空态描述与骨架屏组件，视觉风格与设计 token 一致

### Requirement: 页面级视觉一致性

系统 SHALL 保证所有页面在配色、排版、留白、图标与交互反馈上遵循同一设计系统，形成一致的观感；页面 SHALL 优先复用 Naive UI 组件与既有通用组件，禁止为同一视觉目标重复造轮子。

#### Scenario: 页面观感一致

- **WHEN** 用户从公开首页切换到登录页或个人主页
- **THEN** 页面配色、字体层级、圆角与阴影风格一致，无明显视觉割裂

#### Scenario: 交互反馈一致

- **WHEN** 用户在不同页面执行点赞、收藏、提交表单等操作
- **THEN** 成功/失败反馈（消息提示、loading、按钮状态）遵循同一套 Naive UI 反馈机制与文案风格

