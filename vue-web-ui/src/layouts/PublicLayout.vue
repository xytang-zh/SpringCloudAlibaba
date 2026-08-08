<script setup lang="ts">
/**
 * 公开布局（CSDN 风格）：顶栏 + 左侧菜单 + 内容区 + 页脚。
 * - 左侧菜单（SideMenu）按后端 /menus/public 返回的公开菜单树渲染，仅公开两栏页显示
 * - 折叠状态由 useLayoutStore.sidebarCollapsed 控制（汉堡图标切换），折叠时侧栏隐藏、内容区占满
 * - 详情页/作者主页/消息/私信等独立布局页通过路由 meta.showSideMenu=false 隐藏左侧菜单（保留顶栏）
 */
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { menuApi } from '@sca/api'
import type { MenuVO } from '@sca/types'
import NavBar from '@/components/NavBar.vue'
import SideMenu from '@/components/SideMenu.vue'
import { useLayoutStore } from '@/store/layout'

const route = useRoute()
const layoutStore = useLayoutStore()

/** 公开菜单树（游客可见，从后端接口拉取） */
const publicMenus = ref<MenuVO[]>([])

/** 拉取公开菜单；接口异常时降级为空菜单（不影响页面渲染） */
onMounted(async () => {
  try {
    publicMenus.value = await menuApi.fetchPublicMenus()
  } catch {
    publicMenus.value = []
  }
})

/** 是否显示左侧菜单：路由 meta.showSideMenu 显式关掉则隐藏（独立布局页），默认显示 */
const showSideMenu = computed(() => route.meta.showSideMenu !== false)
/** 左侧菜单是否折叠（折叠时隐藏侧栏） */
const collapsed = computed(() => layoutStore.sidebarCollapsed)
</script>

<template>
  <div class="min-h-screen flex flex-col bg-gray-50">
    <!-- 顶栏（全站统一） -->
    <NavBar />

    <!-- 主体：左侧菜单 + 内容区（两栏） -->
    <div class="flex flex-1 min-w-0">
      <aside
        v-if="showSideMenu && !collapsed"
        class="w-52 shrink-0 bg-white border-r border-gray-200 py-4"
      >
        <SideMenu :menus="publicMenus" />
      </aside>
      <main class="flex-1 min-w-0">
        <router-view />
      </main>
    </div>

    <!-- 页脚 -->
    <footer class="py-6 text-center">
      <n-text depth="3" class="text-xs">Sca 博客 · 企业级一体化智能管理平台示例</n-text>
    </footer>
  </div>
</template>