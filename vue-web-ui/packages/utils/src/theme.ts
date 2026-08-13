/**
 * @sca/utils 主题偏好模块：明暗主题存储的唯一出入口。
 * @description 应用层禁止直接操作 localStorage 读取主题，统一经本模块读写，
 * 与 auth.ts 的 token 封装同理——后续换存储介质只改本文件。
 * 注意：index.html 首字节防闪脚本（frontend-ui-refine）会按 THEME_STORAGE_KEY
 * 直接读取 localStorage 预置 data-theme，请勿随意更改本 key，两处需同步维护。
 */

/** 主题偏好存储键（index.html 内联防闪脚本与 src/hooks/useTheme.ts 共用，改名须三处同步） */
export const THEME_STORAGE_KEY = 'sca-theme'

/** 主题档位：light=浅色  dark=深色 */
export type ThemeMode = 'light' | 'dark'

/**
 * 读取已持久化的主题偏好。
 * @returns 显式保存过的 'light' | 'dark'，从未设置过返回 null（由调用方决定系统偏好/默认值）
 */
export function getThemePreference(): ThemeMode | null {
  const raw = localStorage.getItem(THEME_STORAGE_KEY)
  return raw === 'light' || raw === 'dark' ? raw : null
}

/**
 * 持久化主题偏好（用户手动切换后调用；首次访问不写，保持跟随系统偏好语义）。
 * @param mode 要保存的主题档位
 */
export function setThemePreference(mode: ThemeMode): void {
  localStorage.setItem(THEME_STORAGE_KEY, mode)
}