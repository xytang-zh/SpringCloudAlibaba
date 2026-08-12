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
    // A-P2-05 搜索命中高亮：浅黄底 + 深棕字（原 src/assets/global.css .search-highlight 硬编码值，等价迁移）
    'search-highlight-bg': '#fde68a',
    'search-highlight-text': '#92400e',
    // A-P1-04 markdown 代码块配色（hljs 深色主题，Tokyo-Night 系）：原 ArticleMarkdown scoped 硬编码值等价迁移。
    // 其中 code-bg 块底 / code-text 默认文字 / code-keyword 关键字 / code-string 字符串 / code-comment 注释 / code-number 数字
    // 为设计 D3 的 6 类核心 token；code-title/code-attr/code-meta/code-variable 为剩余 hljs 分组色，
    // 不登记会破坏视觉等价（原 9 组类共 8 种独立色值），故一并注册
    'code-bg': '#1e1e2e',
    'code-text': '#cdd6f4',
    'code-keyword': '#c792ea',
    'code-string': '#9ece6a',
    'code-comment': '#6b7089',
    'code-number': '#f78c6c',
    'code-title': '#82aaff',
    'code-attr': '#c3e88d',
    'code-meta': '#89ddff',
    'code-variable': '#ffcb6b',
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
  },
  /**
   * 层级语义 token（A-P2-01）：UnoCSS 自动生成 z-modal / z-dropdown / z-nav / z-footer / z-default 原子类。
   * 语义映射：modal=1000（应用级最高档，浮层控件）、dropdown=500（抽屉/下拉浮层）、nav=100（吸顶顶栏）、footer=10（页脚抬升）、default=1（默认抬升）。
   * 页面禁止硬编码 z-20 / z-[25] 等裸值，统一引用本组语义类。
   */
  zIndex: {
    modal: 1000,
    dropdown: 500,
    nav: 100,
    footer: 10,
    default: 1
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
    `  --color-search-highlight-bg: ${c['search-highlight-bg']};`,
    `  --color-search-highlight-text: ${c['search-highlight-text']};`,
    `  --color-code-bg: ${c['code-bg']};`,
    `  --color-code-text: ${c['code-text']};`,
    `  --color-code-keyword: ${c['code-keyword']};`,
    `  --color-code-string: ${c['code-string']};`,
    `  --color-code-comment: ${c['code-comment']};`,
    `  --color-code-number: ${c['code-number']};`,
    `  --color-code-title: ${c['code-title']};`,
    `  --color-code-attr: ${c['code-attr']};`,
    `  --color-code-meta: ${c['code-meta']};`,
    `  --color-code-variable: ${c['code-variable']};`,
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
  'section-title': 'text-h3 font-semibold text-text2',
  // A-P2-02 空态语义档位：blank-page 大面积页面空态（列表页内容区，py-24=6rem 垂直留白）/
  // blank-card 卡片内空态（有外层容器时，py-12=3rem 紧凑档）。
  // 注：design D6 原命名 empty-page/empty-card 与 presetUno 内置 empty: 伪类变体（:empty）冲突——
  // 类名会被变体解析 hijack 成 empty: + card 组合（.empty-card:empty），快捷键永不命中，故改名 blank-*
  'blank-page': 'py-24 flex flex-col items-center',
  'blank-card': 'py-12 flex flex-col items-center'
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
