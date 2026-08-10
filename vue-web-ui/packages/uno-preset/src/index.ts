/**
 * @sca/uno-preset 设计 token 预设（UnoCSS）。
 * @description 全站视觉设计 token 的唯一来源：色板、字体、间距、圆角、阴影、断点。
 * 应用层 uno.config.ts 通过 presets: [unoPreset()] 引入，页面原子类可直接引用 token 名
 * （如 text-brand / bg-brand-bg / rounded-lg / shadow-card / shadow-hover）。
 */
import type { Preset, PresetTheme } from 'unocss'

/** 设计 token 命名空间（theme.colors.py 扩展 UnoCSS 默认色板，不影响 tailwind 内置色） */
export const designTokens = {
  colors: {
    // 品牌主色（indigo 系）：primaryColor 与 Naive UI themeOverrides 保持一致
    brand: {
      DEFAULT: '#6366f1', // 主色 indigo-500 / Naive UI primaryColor
      hover: '#818cf8',   // hover 高亮 indigo-400 / primaryColorHover
      pressed: '#4f46e5', // 按下 indigo-600 / primaryColorPressed
      bg: '#eef2ff'       // 浅色强调底 indigo-50（选中菜单/激活 tab）
    },
    // 功能色：与 Naive UI common 段一一对应
    success: '#18a058', // 成功/正常
    warning: '#f0a020', // 警告/待审
    error: '#d03050',   // 错误/删除
    info: '#2080f0'     // 信息
  },
  // 文本/边框/背景语义色（Neutral 系）
  neutral: {
    text1: '#18181b',   // 一级文本（标题）
    text2: '#3f3f46',   // 二级文本
    text3: '#71717a',   // 三级文本（次要）
    border: '#e4e4e7',  // 边框
    'border-light': '#f4f4f5', // 分割线
    page: '#fafafa',    // 页面底色
    card: '#ffffff'     // 卡片底色
  },
  // 圆角刻度：rounded-sm/md/lg/full 覆盖 UnoCSS 默认值
  borderRadius: {
    sm: '6px',      // 小圆角（tag/输入框）
    md: '8px',      // 中圆角（按钮/选择器）
    lg: '12px',     // 大圆角（卡片/弹窗）
    full: '9999px'  // 圆形（头像/胶囊按钮）
  },
  // 阴影刻度：shadow-card/hover/pop
  boxShadow: {
    card: '0 1px 2px rgba(24,24,27,.04)',   // 卡片静态阴影
    hover: '0 4px 12px rgba(24,24,27,.08)', // 卡片 hover 阴影
    pop: '0 4px 16px rgba(24,24,27,.12)'    // 弹窗/下拉阴影
  },
  // 间距基准：4px 刻度（UnoCSS space/p/m 默认即 4px 基准，此处显式声明保证一致性）
  spacing: {
    base: '4px'
  }
} as const

/**
 * 常用组合类 shortcuts：业务页面高频复用的样式组合，避免重复堆原子类。
 * - card：白底圆角卡片 + 静态阴影（列表行/统计卡通用）
 * - card-hover：卡片 hover 提升（上浮 1px + hover 阴影）
 * - page-title：页面标题（一级）
 * - section-title：区块标题（二级）
 */
const shortcuts: Record<string, string> = {
  card: 'bg-card rounded-lg border border-neutral border-solid shadow-card',
  'card-hover': 'transition-all duration-200 hover:shadow-hover hover:-translate-y-0.5',
  'page-title': 'text-xl font-semibold text-text1',
  'section-title': 'text-base font-semibold text-text2'
}

/**
 * 自定义规则规则：text-ellipsis-2 两行省略（正文摘要等场景）。
 */
const rules: Preset<Record<string, unknown>>['rules'] = [
  [
    /^text-ellipsis-(\d+)$/,
    ([, n]) => ({
      '-webkit-line-clamp': n ?? '2',
      display: '-webkit-box',
      '-webkit-box-orient': 'vertical',
      overflow: 'hidden'
    }),
    { autocomplete: 'text-ellipsis-(1|2|3)' }
  ]
]

/**
 * 项目自定义 UnoCSS 预设：合并设计 token 到 theme，并注入 shortcuts/rules。
 * 应用层用法：presets: [presetUno(), presetAttributify(), unoPreset()]（unoPreset 放最后以覆盖默认值）
 */
export function unoPreset(): Preset<PresetTheme> {
  return {
    name: '@sca/uno-preset',
    theme: designTokens as unknown as PresetTheme,
    shortcuts,
    rules
  }
}

export default unoPreset