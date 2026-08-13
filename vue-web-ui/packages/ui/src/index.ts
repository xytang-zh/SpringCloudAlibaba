/**
 * @sca/ui 主题与二次封装出口。
 * @description 设计 token 与主题覆盖在此统一声明，全部应用共用，
 * 保证"整个项目风格一致"；主题色变更只改本包一处。
 * 色板/圆角/阴影与 packages/uno-preset 的 designTokens 保持一致（双通道同一份值）。
 *
 * 明暗双主题（frontend-ui-refine）：导出 lightThemeOverrides / darkThemeOverrides 两套覆盖，
 * 应用层 App.vue 按数据主题切换；dark 套覆盖 key 与 light 套完全一致（value 取 uno-preset
 * colors.dark 暗色档同值），保证组件在深色下无「白底违和」残留。
 * themeOverrides 名保留为 light 套别名（兼容既有引用，后续可删）。
 */
import type { GlobalThemeOverrides } from 'naive-ui'

/** 包名标识（调试/日志用） */
export const UI_PACKAGE_NAME = '@sca/ui'

/** 品牌主色（浅色档）：indigo-500，与 uno-preset designTokens.colors.brand 保持一致 */
export const primaryColor = '#6366f1'

/** 浅色档 Naive UI 主题覆盖：完整设计 token（主色/功能色/圆角/字体/阴影），全站共用 */
export const lightThemeOverrides: GlobalThemeOverrides = {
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

/**
 * 深色档 Naive UI 主题覆盖：覆盖 key 与 light 套一一对应，值取 uno-preset colors.dark 同值。
 * 底色对齐 Naive darkTheme 的 baseColor #101014（页面背景 --color-page 同值），
 * 保证组件底色与 uno-preset 深色变量一致、无半档观感断裂。
 */
export const darkThemeOverrides: GlobalThemeOverrides = {
  common: {
    primaryColor: '#818cf8', // 深色档主色提亮（indigo-400，对照表 brand dark）
    primaryColorHover: '#a5b4fc',
    primaryColorPressed: '#6366f1',
    primaryColorSuppl: '#a5b4fc',
    infoColor: '#70c0e8', // 对齐 Naive darkTheme 功能色
    successColor: '#63e2b7',
    warningColor: '#fcb040',
    errorColor: '#de576d',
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
    itemColorActive: '#23264a', // 深色档选中底（对照表 brand-bg dark，原 #eef2ff 在深底过亮）
    itemTextColorActive: '#a5b4fc', // 深色档选中文字（brand-hover dark）
    itemIconColorActive: '#a5b4fc'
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

/** 兼容旧引用：themeOverrides 指向浅色档（frontend-ui-refine 后逐步迁移到 lightThemeOverrides） */
export const themeOverrides: GlobalThemeOverrides = lightThemeOverrides
