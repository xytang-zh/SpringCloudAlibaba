# md-editor-write Specification

## Purpose
定义撰写文章页的 Markdown 编辑能力：基于 md-editor-v3 提供编辑与分屏实时预览、内置目录/大纲导航与图片上传，替代原 textarea 编辑体验，提升写作效率。
## Requirements
### Requirement: 分屏预览编辑

系统 SHALL 在撰写文章页提供 Markdown 编辑器，编辑区与预览区分屏展示，正文编辑时预览实时渲染；编辑器 SHALL 支持标题、加粗、斜体、列表、引用、代码块、链接、图片等常用 Markdown 语法工具栏。

#### Scenario: 输入正文实时预览

- **WHEN** 作者在编辑器输入或修改 Markdown 正文
- **THEN** 预览区实时渲染对应 HTML，无需手动切换模式

#### Scenario: 工具栏语法辅助

- **WHEN** 作者点击编辑器工具栏按钮（加粗/标题/列表等）
- **THEN** 编辑器在光标处插入对应 Markdown 语法

### Requirement: 目录/大纲导航

系统 SHALL 在撰写页提供文章目录/大纲入口，基于正文各级标题构建目录，展示时可折叠，供作者快速定位章节。

#### Scenario: 展开目录导航

- **WHEN** 作者点击编辑器的目录/大纲按钮
- **THEN** 编辑器侧边展示基于正文标题层级生成的目录，点击目录项可跳转对应章节

#### Scenario: 目录随正文更新

- **WHEN** 作者修改正文中的标题
- **THEN** 目录实时同步更新

### Requirement: 图片上传插入

系统 SHALL 支持作者在正文中插入图片：选择图片后经后端文件上传接口（`POST /api/system/files/upload`）上传，成功后以 Markdown 图片语法回填到光标处；上传失败 SHALL 提示但不阻塞正文编辑。

#### Scenario: 上传图片并回填

- **WHEN** 作者选择一张图片插入正文
- **THEN** 系统上传图片并返回可访问 URL，以 `![...](url)` 形式插入光标处

#### Scenario: 上传失败不阻塞编辑

- **WHEN** 图片上传失败（网络异常/文件过大/未登录）
- **THEN** 系统给出失败提示，正文编辑不受影响，已输入内容保留

