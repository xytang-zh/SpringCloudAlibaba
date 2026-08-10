/**
 * 菜单类型与图标 key 约定。
 * @description 菜单数据由后端数据库（system_menu 表，经 /menus/my 接口返回）驱动，
 * 前端不再维护硬编码菜单。树节点类型统一复用 @sca/types 的 MenuVO，
 * 图标用字符串 key 引用（见 components/icon-map.ts 的 iconMap 映射）。
 */
import type { MenuVO } from '@sca/types'

/** 菜单树节点（复用后端契约 MenuVO：DIRECTORY=目录 / MENU=菜单 / BUTTON=按钮权限点） */
export type MenuTreeNode = MenuVO