/**
 * 导航工具：返回按钮兜底。
 * @description 详情页/404 等页面的「返回」按钮在浏览器历史栈为空（直链/新标签打开）时，
 * router.back() 会静默无反应。统一收口：有历史则后退，无历史则 replace 到兜底页。
 */
import type { Router } from 'vue-router'

/**
 * 智能返回：有历史栈时后退，否则回退到兜底路径。
 * @param router 路由实例
 * @param fallbackPath 无历史时的兜底跳转路径（默认博客首页）
 */
export function navigateBack(router: Router, fallbackPath = '/'): void {
  if (window.history.length > 1) {
    router.back()
  } else {
    router.replace(fallbackPath)
  }
}