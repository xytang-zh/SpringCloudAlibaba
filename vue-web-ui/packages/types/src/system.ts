/** 用户视图对象：个人资料 / 用户列表通用出参 */
export interface UserVO {
  /** 用户 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 登录账号 */
  username: string
  /** 显示昵称 */
  nickname?: string
  /** 邮箱 */
  email?: string
  /** 手机号 */
  phone?: string
  /** 头像 URL */
  avatar?: string
  /** 个人简介 */
  bio?: string
  /** 关注数 */
  followCount?: number
  /** 粉丝数 */
  followerCount?: number
  /** 当前登录用户是否已关注该作者（作者主页场景由后端返回，前端用于初始化关注态） */
  isFollowed?: boolean
  /** 获赞数（该用户所有文章被点赞总数） */
  likeCount?: number
  /** 角色 ID（单角色，雪花 ID 为 string，禁止转 number） */
  roleId?: string
  /** 角色码（如 super_admin/admin/user） */
  roleCode?: string
  /** 账号状态（字符码：TO_BE_ACTIVATED/NORMAL/DISABLE/LOCK/DELETED） */
  status: string
  /** 账号状态文本（如：待激活/正常/禁用） */
  statusText?: string
  /** 最近登录时间 */
  lastLoginTime?: string
  /** 最近登录 IP */
  lastLoginIp?: string
  /** 登录失败计数（登录风控累计） */
  failCount?: number
  /** 锁定截止时间（null 表示未锁定，ISO 字符串） */
  lockUntil?: string
  /** 创建时间 */
  createTime?: string
  /** 角色码列表（单角色场景仅含一个元素，兼容旧前端） */
  roles?: string[]
}

/** 系统用户创建入参（管理员建号） */
export interface UserCreateDTO {
  /** 登录账号（唯一） */
  username: string
  /** 初始密码（后端加密存储） */
  password: string
  /** 显示昵称 */
  nickname?: string
  /** 邮箱 */
  email?: string
  /** 手机号 */
  phone?: string
  /** 角色 ID（单角色，空则默认 user 角色） */
  roleId?: string
}

/** 系统用户更新入参（部分字段可选，仅更新传入字段） */
export interface UserUpdateDTO {
  /** 用户 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 显示昵称 */
  nickname?: string
  /** 邮箱 */
  email?: string
  /** 手机号 */
  phone?: string
  /** 个人简介 */
  bio?: string
  /** 头像 URL */
  avatar?: string
  /** 角色 ID（单角色，null 表示不修改角色） */
  roleId?: string
  /** 账号状态（字符码：NORMAL/DISABLE/DELETED） */
  status?: string
  /** 乐观锁版本号（防止并发覆盖更新） */
  version?: number
}

/** 用户分页查询入参 */
export interface UserPageQuery {
  /** 当前页码（从 1 开始） */
  page: number
  /** 每页条数 */
  size: number
  /** 登录账号模糊匹配（独立查询） */
  username?: string
  /** 显示昵称模糊匹配（独立查询） */
  nickname?: string
  /** 关键字：模糊匹配用户名/昵称（兼容旧调用） */
  keyword?: string
  /** 账号状态过滤（字符码：NORMAL/DISABLE 等） */
  status?: string
  /** 角色 ID 过滤 */
  roleId?: number
  /** 排序字段（如 create_time_desc） */
  orderBy?: string
}

/** 角色实体（对齐后端 Role 实体出参，供用户管理角色下拉使用） */
export interface RoleEntity {
  /** 角色 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 角色编码（唯一，如 super_admin/admin/user） */
  roleCode: string
  /** 角色名称 */
  roleName: string
  /** 权限等级（999=超级管理员 99=管理员 10=用户） */
  permissionLevel?: number
  /** 备注 */
  remark?: string
}

/** 角色视图对象 */
export interface RoleVO {
  /** 角色 ID */
  id: number
  /** 角色编码（唯一，如 super_admin/admin/user） */
  code: string
  /** 角色名称 */
  name: string
  /** 权限等级（999=超级管理员 99=管理员 10=用户；高等级包含低等级权限） */
  permissionLevel?: number
  /** 状态（字符码：NORMAL/DISABLE） */
  status?: string
  /** 状态文本（如：正常/禁用） */
  statusText?: string
  /** 备注 */
  remark?: string
}

/** 菜单类型（字符串枚举，对齐后端 system_menu.menu_type 列） */
export type MenuType = 'DIRECTORY' | 'MENU' | 'BUTTON'

/** 菜单视图对象（动态路由与菜单渲染的数据源，对齐后端 MenuVO） */
export interface MenuVO {
  /** 菜单 ID（雪花 ID，为 string，禁止转 number） */
  id: string
  /** 父菜单 ID（0 为顶级菜单，雪花 ID 为 string） */
  parentId: string
  /** 菜单名称 */
  menuName: string
  /** 类型：DIRECTORY=目录（仅分组不跳转）MENU=菜单（承载跳转）BUTTON=按钮（权限点） */
  menuType: MenuType
  /** 路由路径 */
  path?: string | null
  /** 组件路径（懒加载导入用，如 home/Profile、article/Write） */
  component?: string | null
  /** 权限标识（按钮级用，如 system:user:add） */
  perms?: string | null
  /** 菜单图标 key（映射到 iconMap） */
  icon?: string | null
  /** 排序号（越小越靠前） */
  sort?: number
  /** 是否可见（字符码：SHOW/HIDE） */
  visible?: string
  /** 可见性文本（如：显示/隐藏） */
  visibleText?: string
  /** 状态（字符码：NORMAL/DISABLE） */
  status?: string
  /** 状态文本（如：正常/禁用） */
  statusText?: string
  /** 子菜单 */
  children?: MenuVO[]
}

/** 部门视图对象 */
export interface DeptVO {
  /** 部门 ID */
  id: number
  /** 父部门 ID（0 为顶级部门） */
  parentId: number
  /** 部门名称 */
  name: string
  /** 祖先链（如 0,100,200，用于子树查询） */
  ancestors?: string
  /** 负责人 */
  leader?: string
  /** 排序号 */
  sort?: number
  /** 状态：1=正常 0=停用 */
  status?: number
  /** 子部门 */
  children?: DeptVO[]
}

/** 数据字典视图对象 */
export interface DictVO {
  /** 字典 ID */
  id: number
  /** 字典类型（如 sys_user_sex） */
  type: string
  /** 字典标签（展示用） */
  label: string
  /** 字典值（存储用） */
  value: string
  /** 排序号 */
  sort?: number
  /** 状态：1=正常 0=停用 */
  status?: number
  /** 备注 */
  remark?: string
}

/** 系统参数视图对象（key-value 配置项） */
export interface ParamVO {
  /** 参数 ID */
  id: number
  /** 参数键（唯一） */
  key: string
  /** 参数值 */
  value: string
  /** 备注 */
  remark?: string
  /** 更新时间 */
  updateTime?: string
}

/** 系统通知视图对象 */
export interface NoticeVO {
  /** 通知 ID */
  id: number
  /** 通知标题 */
  title: string
  /** 通知正文 */
  content: string
  /** 类型：1=通知 2=公告 */
  type?: number
  /** 状态：1=草稿 2=已发布 */
  status: number
  /** 创建时间 */
  createTime?: string
  /** 发布时间 */
  publishTime?: string
}
