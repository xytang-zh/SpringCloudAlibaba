import { request } from '../index'
import type { MenuVO } from '@sca/types'

/**
 * 首页公开菜单树（menu_scope=1，游客无需登录）。
 * @returns 公开菜单树（首页/订阅/关注/收藏/历史）
 */
export function fetchPublicMenus() {
  return request.get<MenuVO[]>('/api/system/menus/public')
}

/**
 * 当前登录用户个人主页菜单树（menu_scope=2，经后端按角色过滤）。
 * @returns 个人主页菜单树（目录→菜单两级）
 */
export function fetchMyMenus() {
  return request.get<MenuVO[]>('/api/system/menus/my')
}