/**
 * 全站路由目标路径常量（个人中心入口）。
 * @description 避免组件中散落魔法字符串。注意：个人中心 /home/* 均为动态路由，
 * 其 path 由后端菜单（system_menu.path，经 /menus/my 驱动 addRoute）决定，
 * 本常量取值须与后端菜单 path 对齐（见 script/sql/mysql/04-sca-system-tables.sql），
 * 否则跳转目标会命中兜底重定向。
 */
export const ROUTE = {
  /** 博客首页（公开） */
  HOME: '/',
  /** 个人中心父路由（requiresAuth，内部重定向到 PROFILE） */
  HOME_CENTER: '/home',
  /** 个人主页（我的主页） */
  PROFILE: '/home/profile',
  /** 我的关注 */
  FOLLOWS: '/home/follows',
  /** 我的收藏 */
  FAVORITES: '/home/favorites',
  /** 登录页 */
  LOGIN: '/login'
} as const