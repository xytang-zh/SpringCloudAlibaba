<script setup lang="ts">
/**
 * 通用左侧菜单组件：由后端菜单树（MenuVO）驱动渲染。
 * - 个人主页：传分组菜单树（目录 menuType='DIRECTORY' → 菜单 menuType='MENU'），渲染为分组菜单
 * - 目录仅作为分组展示，点击不触发跳转（n-menu group 类型天然不响应路由跳转）
 * - 侧栏固定显示，滚动由父布局容器控制（三段式布局，无折叠能力）
 */
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { MenuOption } from 'naive-ui'
import type { MenuVO } from '@sca/types'
import { getIcon } from './icon-map'

const props = defineProps<{
  /** 菜单树（个人主页：DIRECTORY 目录→MENU 叶子两级） */
  menus: MenuVO[]
}>()

const route = useRoute()
const router = useRouter()

/** 生成单个菜单选项（图标从 iconMap 取，路径缺失时用菜单 ID 作为选中 key） */
function toOption(node: MenuVO): MenuOption {
  const icon = node.icon ? getIcon(node.icon) : undefined
  return {
    label: node.menuName,
    key: node.path ?? node.id,
    icon: icon ? () => icon : undefined
  }
}

/** n-menu 选项：DIRECTORY 目录构建为 group 分组，MENU 菜单作为叶子 */
const menuOptions = computed<MenuOption[]>(() => {
  const groups = props.menus.filter((n) => n.menuType === 'DIRECTORY' && n.children?.length)
  if (groups.length > 0) {
    return groups.map((g) => ({
      type: 'group' as const,
      label: g.menuName,
      key: g.id,
      children: (g.children ?? []).filter((c) => c.menuType === 'MENU').map(toOption)
    }))
  }
  return props.menus.filter((n) => n.menuType === 'MENU').map(toOption)
})

/** 菜单选中：跳转到对应路由 */
function handleSelect(key: string) {
  router.push(key)
}
</script>

<template>
  <n-menu
    :value="route.path"
    :options="menuOptions"
    :root-indent="16"
    :indent="20"
    @update:value="handleSelect"
  />
</template>