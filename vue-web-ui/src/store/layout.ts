import { defineStore } from 'pinia'
import { ref } from 'vue'

/**
 * 布局状态 Store：维护左侧菜单折叠状态。
 * @description 顶栏汉堡图标切换折叠，跨页面保持（会话内有效），供 SideMenu 与 PublicLayout 消费。
 */
export const useLayoutStore = defineStore('layout', () => {
  /** 左侧菜单是否折叠（折叠时隐藏菜单栏，内容区占满宽度） */
  const sidebarCollapsed = ref(false)

  /** 切换折叠状态 */
  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
  }

  /** 强制设置折叠状态（如路由切换时按需恢复） */
  function setSidebarCollapsed(value: boolean) {
    sidebarCollapsed.value = value
  }

  return { sidebarCollapsed, toggleSidebar, setSidebarCollapsed }
})