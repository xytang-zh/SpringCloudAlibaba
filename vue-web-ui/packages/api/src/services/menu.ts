import { request } from '../index'
import type { MenuVO } from '@sca/types'

/**
 * 当前登录用户菜单树（经后端按角色过滤）。
 * @returns 菜单树（DIRECTORY 目录→MENU 叶子两级）
 */
export function fetchMyMenus() {
  return request.get<MenuVO[]>('/api/system/menus/my')
}