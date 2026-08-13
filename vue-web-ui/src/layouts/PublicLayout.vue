<script setup lang="ts">
/**
 * 公开布局（CSDN 风格单栏）：顶栏 + 内容区 + 页脚。
 * - 已移除左侧菜单栏（变更 menu-enum-and-home-route：首页不再展示公开菜单）
 * - 公开页均为单栏布局，左侧菜单仅个人主页（DashboardLayout）保留
 * - 页脚按路由 meta.hideFooter 隐藏（文章详情页为固定视口布局，不展示页脚；其余公开页保留）
 */
import { useRoute } from 'vue-router'

const route = useRoute()
</script>

<template>
  <div class="min-h-screen flex flex-col bg-page p-2.5 gap-2.5">
    <!-- 顶栏（全站统一，卡片化） -->
    <NavBar />

    <!-- 内容区（单栏占满，无左侧菜单；整体卡片承载页面内容，宽度撑满父容器） -->
    <main class="flex-1 min-w-0 flex flex-col">
      <n-card class="w-full flex-1 card" :bordered="true">
        <router-view />
      </n-card>
    </main>

    <!-- 页脚（详情页按路由 meta 隐藏：hideFooter=true 时不渲染，避免固定视口层下残留文案） -->
    <footer v-if="!route.meta.hideFooter" class="py-6 text-center">
      <n-text depth="3" class="text-xs">Sca 博客 · 企业级一体化智能管理平台示例</n-text>
    </footer>
  </div>
</template>