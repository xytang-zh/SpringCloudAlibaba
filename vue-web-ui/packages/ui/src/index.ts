/**
 * @sca/ui 主题与二次封装出口。
 * @description 设计 token 与主题覆盖在此统一声明，全部应用共用，
 * 保证"整个项目风格一致"；主题色变更只改本包一处。
 * 色板/圆角/阴影与 packages/uno-preset 的 designTokens 保持一致（双通道同一份值）。
 */
import type { GlobalThemeOverrides } from 'naive-ui'

/** 包名标识（调试/日志用） */
export const UI_PACKAGE_NAME = '@sca/ui'

/** 品牌主色：indigo-500，与 uno-preset designTokens.colors.brand 保持一致 */
export const primaryColor = '#6366f1'

/** 全局 Naive UI 主题覆盖：完整设计 token（主色/功能色/圆角/字体/阴影），全站共用 */
export const themeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor,
    primaryColorHover: '#818cf8',
    primaryColorPressed: '#4f46e5',
    primaryColorSuppl: '#818cf8',
    infoColor: '#2080f0',
    successColor: '#18a058',
    warningColor: '#f0a020',
    errorColor: '#d03050',
    borderRadius: '8px',
    borderRadiusSmall: '6px',
    fontFamily: 'Inter, "PingFang SC", "Microsoft YaHei", system-ui, sans-serif'
  },
  Button: {
    borderRadiusMedium: '8px',
    borderRadiusLarge: '10px'
  },
  Card: {
    borderRadius: '12px'
  },
  Menu: {
    borderRadius: '6px',
    itemBorderRadius: '6px',
    itemColorActive: '#eef2ff', // 选中项浅品牌底（indigo-50，与 uno-preset brand.bg 一致）
    itemTextColorActive: '#4f46e5', // 选中项文字品牌压色（indigo-600）
    itemIconColorActive: '#4f46e5' // 选中项图标品牌压色
  },
  Tag: {
    borderRadius: '6px'
  },
  Input: {
    borderRadius: '8px'
  },
  DataTable: {
    borderRadius: '12px'
  },
  Modal: {
    borderRadius: '12px'
  }
}
