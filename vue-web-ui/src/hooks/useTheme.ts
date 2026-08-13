/**
 * useTheme：明暗主题状态单例 hook（frontend-ui-refine）。
 * @description 数据主题驱动：切换只改 document.documentElement 的 data-theme 属性，样式表现
 * 由 uno-preset 双档 CSS 变量 + Naive UI 双套 themeOverrides 承接，不发请求、不刷新页面。
 *
 * 初始值解析策略（与 index.html 首字节防闪脚本保持一致，两处必须同步维护）：
 * 1. localStorage 显式偏好（@sca/utils THEME_STORAGE_KEY，户手动切换过）；
 * 2. 未设置过 → 跟随操作系统 prefers-color-scheme（仅作为初始值来源，不驱动样式）；
 * 3. 均不可得 → 'light'。
 */
import { ref, watch } from 'vue'
import { getThemePreference, setThemePreference } from '@sca/utils'
import type { ThemeMode } from '@sca/utils'

/** 解析初始主题：本地显式偏好 → 系统偏好 → light（与 index.html 防闪脚本同策略） */
function resolveInitialTheme(): ThemeMode {
  const saved = getThemePreference()
  if (saved) {
    return saved
  }
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

/** 主题状态：模块级单例，任意组件 import 均拿到同一份状态（跨组件共享，无需 Pinia） */
export const theme = ref<ThemeMode>(resolveInitialTheme())

/** 当前是否深色（App.vue 绑定 Naive darkTheme 用） */
export const isDark = ref(theme.value === 'dark')

/** 同步 DOM：把主题落到 html[data-theme]，启动与切换时各执行一次 */
function applyTheme(mode: ThemeMode): void {
  document.documentElement.dataset.theme = mode
}

/** 挂载初始主题（index.html 防闪脚本在首字节已设置，此处幂等重放防脚本异常时兜底） */
applyTheme(theme.value)

/** 主题变化联动：DOM 属性 + 持久化（用户显式切换才写存储，首次跟随系统不落盘） */
watch(theme, (next) => {
  applyTheme(next)
  isDark.value = next === 'dark'
  setThemePreference(next)
})

/** 一键切换明暗 */
export function toggleTheme(): void {
  theme.value = theme.value === 'dark' ? 'light' : 'dark'
}