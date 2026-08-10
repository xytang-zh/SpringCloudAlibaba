<script setup lang="ts">
/**
 * 个人主页右侧内容区顶部面包屑：由菜单树推导「目录 / 菜单」两级。
 * - 从 userStore.menus 树 DFS 匹配当前路由 path 对应的 MENU 叶子，取其名称与父 DIRECTORY 名称
 * - 未命中（未知/未下发路径）不渲染，避免破坏布局
 */
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/store/user'
import type { MenuVO } from '@sca/types'

const route = useRoute()
const userStore = useUserStore()

/** 当前路由在菜单树中的「目录 → 菜单」两段名（未命中返回 null） */
const crumbs = computed<{ directory: string; menu: string } | null>(() => {
  const find = (nodes: MenuVO[], parent?: MenuVO): { directory: string; menu: string } | null => {
    for (const node of nodes) {
      if (node.menuType === 'MENU' && node.path === route.path) {
        return { directory: parent?.menuName ?? '', menu: node.menuName }
      }
      if (node.children?.length) {
        const hit = find(node.children, node)
        if (hit) {
          return hit
        }
      }
    }
    return null
  }
  return find(userStore.menus)
})
</script>

<template>
  <n-breadcrumb v-if="crumbs" class="mb-4">
    <n-breadcrumb-item v-if="crumbs.directory">{{ crumbs.directory }}</n-breadcrumb-item>
    <n-breadcrumb-item>{{ crumbs.menu }}</n-breadcrumb-item>
  </n-breadcrumb>
</template>