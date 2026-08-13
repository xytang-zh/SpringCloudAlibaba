/**
 * @sca/uno-preset 设计 token 预设（UnoCSS）。
 * @description 全站视觉设计 token 的唯一来源：色板、字体、间距、圆角、阴影、断点。
 * 应用层 uno.config.ts 通过 presets: [unoPreset()] 引入，页面原子类可直接引用 token 名
 * （如 text-brand / bg-brand-bg / rounded-lg / shadow-card / shadow-hover）。
 *
 * 双通道导出（frontend-ui-refine 重构）：
 * 1. UnoCSS theme 原子类通道：text-like / bg-danger-deep / text-brand ...
 *    值全部引用 CSS 变量（var(--color-X, hex)）——原子类在明暗切换时随之切换，
 *    未注入变量（如 SSG/直开文件）时回落 hex。不要把 theme.colors 写成裸 hex，
 *    否则暗色主题下原子类保持浅色值（历史教训：曾整页黑字黑底）。
 * 2. CSS var 通道：colorPalette 定义明暗两档 hex，preflight 输出
 *    :root { --color-like: #f59e0b; ... } 与 [data-theme='dark'] { 同键覆盖 }
 *    （深色块声明在后、选择器特异性更高，天然覆盖浅色档），
 *    供 scoped style / linear-gradient 与原子类通道引用。
 *
 * 明/暗两态值对照表（dark 档取值依据 = design.md D4）：
 * | token            | light      | dark       | 说明                                    |
 * |------------------|------------|------------|-----------------------------------------|
 * | page             | #fafafa    | #101014    | 页面底（Naive darkTheme baseColor 对齐）|
 * | card             | #ffffff    | #18181c    | 卡片/面板底                              |
 * | text1            | #18181b    | #e4e4e7    | 正文标题（≥4.5:1）                       |
 * | text2            | #3f3f46    | #a1a1aa    | 次要正文（≥4.5:1）                       |
 * | text3            | #71717a    | #8c8c94    | 弱化文字（≥3:1）                         |
 * | border           | #e4e4e7    | #2a2b30    | 分隔线/描边                              |
 * | border-light     | #f4f4f5    | #202124    | 更浅分隔线                               |
 * | brand            | #6366f1    | #818cf8    | 主色提亮保证深底对比度                    |
 * | brand-hover      | #818cf8    | #a5b4fc    |                                          |
 * | brand-pressed    | #4f46e5    | #6366f1    |                                          |
 * | brand-bg         | #eef2ff    | #23264a    | 品牌浅底（菜单选中底等）                  |
 * | brand-foreground | #ffffff    | #ffffff    | 品牌底上的前景（avatar 首字母等）         |
 * | success/warn/err | ...        | N 系调亮   | 对齐 Naive darkTheme 功能色              |
 * | like             | #f59e0b    | #fbbf24    | 点赞收藏强调色                           |
 * | danger-deep      | #ef4444    | #f87171    | 危险强调                                 |
 * | danger-bg        | #fef2f2    | #3a1f23    | 危险浅底（删除 hover 等）                |
 * | stat-card-bg     | #f0fdfa    | #102f29    | 统计卡深绿味底                           |
 * | login-gradient-* | 亮紫系      | 加深一档   | 登录页渐变暗色加深                       |
 * | search-*-bg/text | #fde68a/#92400e | #78350f/#fde68a | 高亮字底反转（深底亮字）      |
 * | code-*           | Tokyo-Night 系 | 不变     | 代码块本就深色，双档同值                  |
 */
import type { Preset, PresetTheme } from 'unocss'

/**
 * 明暗两档 hex 色值表：preflight CSS 变量注入的唯一源（与 design.md D4 对照表、packages/ui 双套
 * themeOverrides 保持同值）。theme.colors 的值通过 tok() 引用本节键。
 */
export const colorPalette = {
  light: {
    success: '#18a058',
    warning: '#f0a020',
    error: '#d03050',
    info: '#2080f0',
    brand: '#6366f1',
    'brand-hover': '#818cf8',
    'brand-pressed': '#4f46e5',
    'brand-bg': '#eef2ff',
    'brand-foreground': '#ffffff',
    text1: '#18181b',
    text2: '#3f3f46',
    text3: '#71717a',
    'neutral-text1': '#18181b',
    'neutral-text2': '#3f3f46',
    'neutral-text3': '#71717a',
    'neutral-border': '#e4e4e7',
    'neutral-border-light': '#f4f4f5',
    'neutral-page': '#fafafa',
    'neutral-card': '#ffffff',
    border: '#e4e4e7',
    'border-light': '#f4f4f5',
    page: '#fafafa',
    card: '#ffffff',
    like: '#f59e0b',
    'danger-deep': '#ef4444',
    'danger-bg': '#fef2f2',
    'login-gradient-start': '#6366f1',
    'login-gradient-end': '#7c3aed',
    'stat-card-bg': '#f0fdfa',
    'search-highlight-bg': '#fde68a',
    'search-highlight-text': '#92400e',
    'code-bg': '#1e1e2e',
    'code-text': '#cdd6f4',
    'code-keyword': '#c792ea',
    'code-string': '#9ece6a',
    'code-comment': '#6b7089',
    'code-number': '#f78c6c',
    'code-title': '#82aaff',
    'code-attr': '#c3e88d',
    'code-meta': '#89ddff',
    'code-variable': '#ffcb6b'
  },
  dark: {
    success: '#63e2b7',
    warning: '#fcb040',
    error: '#de576d',
    info: '#70c0e8',
    brand: '#818cf8',
    'brand-hover': '#a5b4fc',
    'brand-pressed': '#6366f1',
    'brand-bg': '#23264a',
    'brand-foreground': '#ffffff',
    text1: '#e4e4e7',
    text2: '#a1a1aa',
    text3: '#8c8c94',
    'neutral-text1': '#e4e4e7',
    'neutral-text2': '#a1a1aa',
    'neutral-text3': '#8c8c94',
    'neutral-border': '#2a2b30',
    'neutral-border-light': '#202124',
    'neutral-page': '#101014',
    'neutral-card': '#18181c',
    border: '#2a2b30',
    'border-light': '#202124',
    page: '#101014',
    card: '#18181c',
    like: '#fbbf24',
    'danger-deep': '#f87171',
    'danger-bg': '#3a1f23',
    'login-gradient-start': '#4f46e5',
    'login-gradient-end': '#6d28d9',
    'stat-card-bg': '#102f29',
    'search-highlight-bg': '#78350f',
    'search-highlight-text': '#fde68a',
    'code-bg': '#1e1e2e',
    'code-text': '#cdd6f4',
    'code-keyword': '#c792ea',
    'code-string': '#9ece6a',
    'code-comment': '#6b7089',
    'code-number': '#f78c6c',
    'code-title': '#82aaff',
    'code-attr': '#c3e88d',
    'code-meta': '#89ddff',
    'code-variable': '#ffcb6b'
  }
} as const

/** palette 键（与 buildColorVarDecls 输出变量名一一对应） */
type PaletteKey = keyof typeof colorPalette.light

/**
 * theme.colors 值的标准写法：CSS 变量引用。
 * @example tok('text1') → "var(--color-text1)"
 * @note 不带 hex fallback：UnoCSS 0.62 的颜色解析器（resolveColor）对含 fallback 的
 * `var(--x, #hex)` 会走 opacity 拆解通道（如 bg-* 类被拆成 rgb(fallback / var(--un-bg-opacity))，
 * 丢失变量引用，实测 .bg-card 输出 rgb(255 255 255...) 黑底场景翻车）——
 * 纯 `var(--x)` 形态（isCSSVar）才能被原子类原样保留。变量由本预设 preflight 恒注入，无 fallback 场景可靠。
 */
function tok(key: PaletteKey): string {
  return `var(--color-${key})`
}

export const designTokens = {
  colors: {
    brand: {
      // 原子类通道经 tok() 引变量：text-brand / bg-brand-bg / text-brand-pressed 随主题双档切换
      DEFAULT: tok('brand'),
      hover: tok('brand-hover'),
      pressed: tok('brand-pressed'),
      bg: tok('brand-bg')
    },
    // 品牌底上前景色（avatar 首字母/品牌按钮文字等，双档同值白字，沿用例）
    'brand-foreground': tok('brand-foreground'),
    success: tok('success'),
    warning: tok('warning'),
    error: tok('error'),
    info: tok('info'),
    like: tok('like'),
    'danger-deep': tok('danger-deep'),
    // 危险浅底色（CommentPanel 删除 hover 底，暗色档给深红底）
    'danger-bg': tok('danger-bg'),
    'login-gradient-start': tok('login-gradient-start'),
    'login-gradient-end': tok('login-gradient-end'),
    'stat-card-bg': tok('stat-card-bg'),
    // A-P2-05 搜索命中高亮：浅黄底 + 深棕字（原 .search-highlight 硬编码等价迁移）
    'search-highlight-bg': tok('search-highlight-bg'),
    'search-highlight-text': tok('search-highlight-text'),
    // A-P1-04 markdown 代码块配色（hljs 深色主题，Tokyo-Night 系）：双档同值，无暗色差异
    'code-bg': tok('code-bg'),
    'code-text': tok('code-text'),
    'code-keyword': tok('code-keyword'),
    'code-string': tok('code-string'),
    'code-comment': tok('code-comment'),
    'code-number': tok('code-number'),
    'code-title': tok('code-title'),
    'code-attr': tok('code-attr'),
    'code-meta': tok('code-meta'),
    'code-variable': tok('code-variable'),
    text1: tok('text1'),
    text2: tok('text2'),
    text3: tok('text3'),
    // 中性色扁平化（frontend-ui-refine 实测）：UnoCSS 0.62 对嵌套对象子键（colors.neutral.text1）不生成
    // 原子类，故 neutral-* 全部上移为顶层键；保留 neutral 对象仅承载 DEFAULT 供 border-neutral 类解析
    // （该风格类在 card shortcut / NavBar 使用，Uno 对对象色取 DEFAULT 值）
    neutral: {
      DEFAULT: tok('border')
    },
    'neutral-text1': tok('neutral-text1'),
    'neutral-text2': tok('neutral-text2'),
    'neutral-text3': tok('neutral-text3'),
    'neutral-border': tok('neutral-border'),
    'neutral-border-light': tok('neutral-border-light'),
    'neutral-page': tok('neutral-page'),
    'neutral-card': tok('neutral-card'),
    page: tok('neutral-page'),
    card: tok('neutral-card')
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
   * display 档（28px）为登录页卡片标题专用（原裸值迁移，不入 h1 档保持视觉不等价 32px）。
   * display-xl 档（72px，frontend-ui-audit）为 404 大标题专用（原 text-7xl 裸类收敛，亦是超语义档位不入 h1 族）。
   */
  fontSize: {
    body: '14px',
    'body-lg': '16px',
    display: '28px',
    'display-xl': '72px',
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

/**
 * 单档 CSS 变量声明生成（浅色档与深色档共用模板，色值取自 colorPalette）。
 * @param p 某一档的色值表（palette.light 或 palette.dark）
 * @returns 形如 "  --color-page: #fafafa;" 的声明数组
 */
function buildColorVarDecls(p: { [K in PaletteKey]: string }): string[] {
  const v = (key: PaletteKey): string => `${p[key]};`
  return [
    `  --color-success: ${v('success')}`,
    `  --color-warning: ${v('warning')}`,
    `  --color-error: ${v('error')}`,
    `  --color-info: ${v('info')}`,
    `  --color-brand: ${v('brand')}`,
    `  --color-brand-hover: ${v('brand-hover')}`,
    `  --color-brand-pressed: ${v('brand-pressed')}`,
    `  --color-brand-bg: ${v('brand-bg')}`,
    `  --color-brand-foreground: ${v('brand-foreground')}`,
    `  --color-text1: ${v('text1')}`,
    `  --color-text2: ${v('text2')}`,
    `  --color-text3: ${v('text3')}`,
    `  --color-neutral-text1: ${v('neutral-text1')}`,
    `  --color-neutral-text2: ${v('neutral-text2')}`,
    `  --color-neutral-text3: ${v('neutral-text3')}`,
    `  --color-neutral-border: ${v('neutral-border')}`,
    `  --color-neutral-border-light: ${v('neutral-border-light')}`,
    `  --color-neutral-page: ${v('neutral-page')}`,
    `  --color-neutral-card: ${v('neutral-card')}`,
    `  --color-border: ${v('border')}`,
    `  --color-border-light: ${v('border-light')}`,
    `  --color-page: ${v('page')}`,
    `  --color-card: ${v('card')}`,
    `  --color-like: ${v('like')}`,
    `  --color-danger-deep: ${v('danger-deep')}`,
    `  --color-danger-bg: ${v('danger-bg')}`,
    `  --color-login-gradient-start: ${v('login-gradient-start')}`,
    `  --color-login-gradient-end: ${v('login-gradient-end')}`,
    `  --color-stat-card-bg: ${v('stat-card-bg')}`,
    `  --color-search-highlight-bg: ${v('search-highlight-bg')}`,
    `  --color-search-highlight-text: ${v('search-highlight-text')}`,
    `  --color-code-bg: ${v('code-bg')}`,
    `  --color-code-text: ${v('code-text')}`,
    `  --color-code-keyword: ${v('code-keyword')}`,
    `  --color-code-string: ${v('code-string')}`,
    `  --color-code-comment: ${v('code-comment')}`,
    `  --color-code-number: ${v('code-number')}`,
    `  --color-code-title: ${v('code-title')}`,
    `  --color-code-attr: ${v('code-attr')}`,
    `  --color-code-meta: ${v('code-meta')}`,
    `  --color-code-variable: ${v('code-variable')}`
  ]
}

/**
 * 明暗双档 CSS 变量注入。
 * :root 为浅色档（默认），[data-theme='dark'] 以相同变量名覆盖为深色档——
 * 深色块声明在后、选择器特异性更高，页面 scoped 样式、原子类通道与组件 token 双击即切换。
 */
function buildColorVarsCSS(): string {
  return [
    ':root {',
    // shadow-pop 语义变量（Login 卡片阴影等 scoped 引用；深色档阴影加深避免黑底上无层次）
    '  --shadow-pop: 0 4px 16px rgba(24, 24, 27, 0.12);',
    // 字号语义变量（frontend-ui-audit）：供 scoped style 引用（CommentPanel/TocNav 等组件内部字号
    // 无法用原子类时走变量，与 fontSize token 同值——body=14 body-lg=16 display=28 display-xl=72
    // h1=32 h2=24 h3=20 small=12，单档不分明暗）
    '  --font-size-body: 14px;',
    '  --font-size-body-lg: 16px;',
    '  --font-size-display: 28px;',
    '  --font-size-display-xl: 72px;',
    '  --font-size-h1: 32px;',
    '  --font-size-h2: 24px;',
    '  --font-size-h3: 20px;',
    '  --font-size-small: 12px;',
    ...buildColorVarDecls(colorPalette.light as never),
    '}',
    `[data-theme='dark'] {`,
    '  --shadow-pop: 0 4px 16px rgba(0, 0, 0, 0.45);',
    ...buildColorVarDecls(colorPalette.dark as never),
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