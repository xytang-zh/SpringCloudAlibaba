/**
 * UnoCSS 配置：加载 @sca/uno-preset 设计 token 预设。
 * @description 设计 token 唯一来源在 packages/uno-preset/src/index.ts（色板/圆角/阴影/间距/断点），
 * 此处经相对路径引入（uno-preset 尚未注册为 workspace 依赖），页面原子类可使用 token 名
 * （如 text-brand / bg-brand-bg / rounded-lg / shadow-card / shadow-hover）。
 * TODO: 待 uno-preset 注册为 pnpm workspace 依赖后，改为 import { unoPreset } from '@sca/uno-preset'
 */
import { defineConfig, presetUno, presetAttributify } from 'unocss'
import { unoPreset } from './packages/uno-preset/src/index'

export default defineConfig({
  presets: [
    // dark: 变体挂到数据主题（frontend-ui-refine）：CLAUDE.md「暗黑模式用 dark: 前缀，禁止 prefers-color-scheme」，
    // dark 原子类（如 dark:bg-neutral-card）在 [data-theme='dark'] 下生效，与 uno-preset 双档 CSS 变量同源
    presetUno({ dark: { light: '[data-theme="light"]', dark: '[data-theme="dark"]' } }),
    presetAttributify(),
    // 项目预设放最后，覆盖默认色板/圆角/阴影的冲突 key
    unoPreset()
  ]
})