<script setup lang="ts">
/**
 * 应用根组件：Naive UI 全局配置 Provider。
 * - locale/date-locale：中文语言包（固定，跟随浏览器语言选项暂不引入）
 * - theme/theme-overrides：明暗双主题（frontend-ui-refine）——
 *   浅色态 :theme 为 null + lightThemeOverrides；深色态 :theme 为 darkTheme + darkThemeOverrides，
 *   切换只改 theme ref，DOM 由 useTheme 控制 html[data-theme]，组件与页面样式同步切换
 */
import { computed } from 'vue'
import { darkTheme, dateZhCN, zhCN } from 'naive-ui'
import { darkThemeOverrides, lightThemeOverrides } from '@sca/ui'
import { theme } from '@/hooks/useTheme'

const isDark = computed(() => theme.value === 'dark')
</script>

<template>
  <n-config-provider
    :locale="zhCN"
    :date-locale="dateZhCN"
    :theme="isDark ? darkTheme : null"
    :theme-overrides="isDark ? darkThemeOverrides : lightThemeOverrides"
  >
    <router-view />
  </n-config-provider>
</template>