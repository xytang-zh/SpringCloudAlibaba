import { request } from '../index'
import type { RoleEntity } from '@sca/types'

/**
 * 角色列表（管理员，供用户管理新增/修改表单的角色下拉使用）。
 * @returns 全部启用角色（对齐后端 Role 实体字段）
 */
export function listRoles() {
  return request.get<RoleEntity[]>('/api/system/roles')
}