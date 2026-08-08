<script setup lang="ts">
/**
 * 个人主页布局：顶栏（NavBar）+ 左侧分组菜单 + 右侧内容（两栏）。
 * - 左侧菜单由后端 /menus/my 返回的菜单树驱动（userStore.menus，两级分组）
 * - 折叠状态由 useLayoutStore.sidebarCollapsed 控制，汉堡图标切换
 * - 侧栏底部保留当前用户昵称与退出登录入口
 */
import { computed } from 'vue'
import NavBar from '@/components/NavBar.vue'
import SideMenu from '@/components/SideMenu.vue'
import { useUserStore } from '@/store/user'
import { useLayoutStore } from '@/store/layout'

const userStore = useUserStore()
const layoutStore = useLayoutStore()

/** 左侧菜单是否折叠（折叠时隐藏侧栏） */
const collapsed = computed(() => layoutStore.sidebarCollapsed)

/** 退出登录并返回首页 */
async function handleLogout() {
  await userStore.logout()
  window.location.href = '/'
}
</script>

<template>
  <div class="min-h-screen flex flex-col bg-gray-50">
    <!-- 顶栏（全站统一） -->
    <NavBar />

    <!-- 主体：左侧分组菜单 + 内容区（两栏） -->
    <div class="flex flex-1 min-w-0">
      <aside
        v-if="!collapsed"
        class="w-52 shrink-0 bg-white border-r border-gray-200 py-4 flex flex-col"
      >
        <div class="flex-1 overflow-y-auto">
          <SideMenu :menus="userStore.menus" />
        </div>
        <div class="px-4 py-3 border-t border-gray-100">
          <n-text depth="3" class="text-xs block mb-2 truncate">
            {{ userStore.userInfo?.nickname ?? userStore.userInfo?.username }}
          </n-text>
          <n-button size="small" block @click="handleLogout">退出登录</n-button>
        </div>
      </aside>

      <main class="flex-1 min-w-0 p-6">
        <router-view />
      </main>
    </div>
  </div>
</template>