/**
 * @sca/uno-preset 设计 token 预设（UnoCSS）。
 * @description 全站视觉设计 token 的唯一来源：色板、字体、间距、圆角、阴影、断点。
 * 应用层 uno.config.ts 通过 presets: [unoPreset()] 引入，页面原子类可直接引用 token 名
 * （如 text-brand / bg-brand-bg / rounded-lg / shadow-card / shadow-hover）。
 *
 * 双通道导出：
 * 1. UnoCSS theme 原子类通道：text-like / bg-danger-deep / text-brand ...
 * 2. CSS var 通道：:root { --color-like: #f59e0b; ... }，供 scoped style / linear-gradient 引用
 */
import type { Preset, PresetTheme } from 'unocss'

export const designTokens = {
  colors: {
    brand: {
      DEFAULT: '#6366f1',
      hover: '#818cf8',
      pressed: '#4f46e5',
      bg: '#eef2ff'
    },
    success: '#18a058',
    warning: '#f0a020',
    error: '#d03050',
    info: '#2080f0',
    like: '#f59e0b',
    'danger-deep': '#ef4444',
    'login-gradient-start': '#6366f1',
    'login-gradient-end': '#7c3aed',
    'stat-card-bg': '#f0fdfa',
    text1: '#18181b',
    text2: '#3f3f46',
    text3: '#71717a',
    neutral: {
      text1: '#18181b',
      text2: '#3f3f46',
      text3: '#71717a',
      border: '#e4e4e7',
      'border-light': '#f4f4f5',
      page: '#fafafa',
      card: '#ffffff'
    },
    page: '#fafafa',
    card: '#ffffff'
  },
  borderRadius: {
    sm: '6px',
    md: '8px',
    lg: '12px',
    full: '9999px'
  },
  boxShadow: {
    card: '0 1px 2px rgba(24,24,27,.04)',
    hover: '0 4px 12px rgba(24,24,27,.08)',
    pop: '0 4px 16px rgba(24,24,27,.12)',
    // A-P2-03：ArticleDetail 目录抽屉（<1024px 固定侧栏）阴影，scoped 裸值 token 化后引用 shadow-drawer
    drawer: '0 0 24px rgba(0, 0, 0, 0.12)'
  },
  spacing: {
    base: '4px'
  },
  /**
   * 字号语义 token（A-P1-05）：UnoCSS 自动生成 text-body / text-body-lg / text-h1 / text-h2 / text-h3 / text-small 原子类。
   * 语义映射：text-body=14px（≈原 text-sm）、text-body-lg=16px（≈原 text-base）、text-h1=32px、text-h2=24px、text-h3=20px（≈原 text-xl）、text-small=12px。
   * 页面禁止硬编码 text-sm/text-lg/text-xl/text-base，统一引用本组语义类。
   */
  fontSize: {
    body: '14px',
    'body-lg': '16px',
    h1: '32px',
    h2: '24px',
    h3: '20px',
    small: '12px'
  },
  /**
   * 响应式断点 token（A-P2-03）：与 Tailwind 标准四级对齐，页面禁止硬编码 @media 断点值。
   * 生成 md: / lg: 等前缀原子类（如 md:flex-col、lg:grid-cols-2）。
   */
  screens: {
    sm: '640px',
    md: '768px',
    lg: '1024px',
    xl: '1280px'
  }
} as const

function buildColorVarsCSS(): string {
  const c = designTokens.colors
  return [
    ':root {',
    '  --color-success: #18a058;',
    '  --color-warning: #f0a020;',
    '  --color-error: #d03050;',
    '  --color-info: #2080f0;',
    `  --color-brand: ${c.brand.DEFAULT};`,
    `  --color-brand-hover: ${c.brand.hover};`,
    `  --color-brand-pressed: ${c.brand.pressed};`,
    `  --color-brand-bg: ${c.brand.bg};`,
    `  --color-text1: ${c.text1};`,
    `  --color-text2: ${c.text2};`,
    `  --color-text3: ${c.text3};`,
    `  --color-neutral-text1: ${c.neutral.text1};`,
    `  --color-neutral-text2: ${c.neutral.text2};`,
    `  --color-neutral-text3: ${c.neutral.text3};`,
    `  --color-neutral-border: ${c.neutral.border};`,
    `  --color-neutral-border-light: ${c.neutral['border-light']};`,
    `  --color-neutral-page: ${c.neutral.page};`,
    `  --color-neutral-card: ${c.neutral.card};`,
    `  --color-border: ${c.neutral.border};`,
    `  --color-border-light: ${c.neutral['border-light']};`,
    `  --color-page: ${c.neutral.page};`,
    `  --color-card: ${c.neutral.card};`,
    `  --color-like: ${c.like};`,
    `  --color-danger-deep: ${c['danger-deep']};`,
    `  --color-login-gradient-start: ${c['login-gradient-start']};`,
    `  --color-login-gradient-end: ${c['login-gradient-end']};`,
    `  --color-stat-card-bg: ${c['stat-card-bg']};`,
    '}'
  ].join('\n')
}

const preflight: Preset['preflights'] = [
  {
    layer: 'base',
    getCSS: () => buildColorVarsCSS()
  }
]

const shortcuts: Record<string, string> = {
  card: 'bg-card rounded-lg border border-neutral border-solid shadow-card',
  'card-hover': 'transition-all duration-200 hover:shadow-hover hover:-translate-y-0.5',
  // A-P1-01 padding 语义档位：card-p4/p-3/p-2 对应 n-card content-style 三档（16px/12px/8px）
  'card-p4': 'p-4',
  'card-p3': 'p-3',
  'card-p2': 'p-2',
  // A-P1-05 标题体系：page-title 引用 text-h2(24px)、section-title 引用 text-h3(20px)，font-weight/颜色保持原值
  'page-title': 'text-h2 font-semibold text-text1',
  'section-title': 'text-h3 font-semibold text-text2'
}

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

export function unoPreset(): Preset<PresetTheme> {
  return {
    name: '@sca/uno-preset',
    theme: designTokens as unknown as PresetTheme,
    preflights: preflight,
    shortcuts,
    rules
  }
}

export default unoPreset
