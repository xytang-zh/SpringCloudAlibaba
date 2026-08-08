<script setup lang="ts">
/**
 * 通用左侧菜单组件：由后端菜单树（MenuVO）驱动渲染。
 * - 公开布局：传平铺公开菜单（全部 menu_type=2），渲染为扁平菜单
 * - 个人主页：传分组菜单树（目录 menu_type=1 → 菜单 menu_type=2），渲染为分组菜单
 * - 折叠/展开由父布局按 useLayoutStore.sidebarCollapsed 控制容器宽度
 */
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { MenuOption } from 'naive-ui'
import type { MenuVO } from '@sca/types'
import { getIcon } from './icon-map'

const props = defineProps<{
  /** 菜单树（个人主页：目录→菜单两级；公开：平铺叶子） */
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

/** n-menu 选项：分组模式构建为 group 类型，平铺模式直接映射 */
const menuOptions = computed<MenuOption[]>(() => {
  const groups = props.menus.filter((n) => n.menuType === 1 && n.children?.length)
  if (groups.length > 0) {
    return groups.map((g) => ({
      type: 'group' as const,
      label: g.menuName,
      key: g.id,
      children: (g.children ?? []).filter((c) => c.menuType === 2).map(toOption)
    }))
  }
  return props.menus.filter((n) => n.menuType === 2).map(toOption)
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