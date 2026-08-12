## MODIFIED Requirements

### Requirement: 角色表三角色等级模型

`system_role` SHALL 仅保留两个内置角色：`admin`（角色名「管理员」，`permission_level=99`）、`user`（「用户」，`permission_level=10`），数值越大权限越高；`super_admin` 角色（`permission_level=999`）SHALL 被删除，其原角色-菜单绑定与全权限语义 SHALL 迁移至 `admin` 角色。角色表 SHALL 包含字段：`id`（雪花主键）、`role_code`（角色编码，唯一）、`role_name`（角色名称）、`permission_level`（权限等级）、`sort`（排序）、`status`（NORMAL=正常 DISABLE=禁用）、`remark`（备注）及审计字段（creator/create_time/updater/update_time/version/deleted）。SHALL 删除 `data_scope` 字段（部门语义已移除）。

#### Scenario: 双角色内置

- **WHEN** 查询 `system_role` 表种子数据
- **THEN** 存在 admin/user 两行，permission_level 分别为 99/10，role_code 唯一；不存在 `super_admin` 行

#### Scenario: 字段合规

- **WHEN** 检查 `system_role` 表结构
- **THEN** 含 role_code、role_name、permission_level、sort、status、remark 及审计字段，不含 data_scope 字段

### Requirement: 权限等级继承

角色权限 SHALL 遵循等级继承：对于 `permission_level = L` 的用户，其可见菜单/权限点 SHALL 为所有 `permission_level ≤ L` 的角色通过 `system_role_menu` 绑定菜单的并集，高等级角色自动包含低等级角色全部权限。AUTHOR 角色 SHALL 被删除，其原角色-菜单绑定 SHALL 迁移至 `user` 角色；`super_admin` 角色 SHALL 被删除，其原角色-菜单绑定 SHALL 迁移至 `admin` 角色。

#### Scenario: 等级继承并集

- **WHEN** 查询 admin（level 99）用户的菜单列表
- **THEN** 返回 admin 自身绑定菜单与 user（level 10）绑定菜单的并集，admin 继承原 super_admin 的全部菜单绑定，即全量菜单

#### Scenario: 低等级仅见自身

- **WHEN** 查询 user（level 10）用户的菜单列表
- **THEN** 仅返回 user 角色绑定菜单，不包含 admin 独有菜单