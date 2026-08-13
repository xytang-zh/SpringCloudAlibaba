<script setup lang="ts">
/**
 * Markdown 渲染组件：将 Markdown 源码渲染为安全 HTML。
 * - 语法高亮用 highlight.js（按需注册常见语言，控制包体积）
 * - 输出经 DOMPurify 白名单过滤，防 XSS
 * - 渲染时提取标题生成目录（toc-updated 事件），供 TocNav 使用
 */
import { ref, watch } from 'vue'
import MarkdownIt from 'markdown-it'
import hljs from 'highlight.js/lib/core'
import javascript from 'highlight.js/lib/languages/javascript'
import typescript from 'highlight.js/lib/languages/typescript'
import java from 'highlight.js/lib/languages/java'
import xml from 'highlight.js/lib/languages/xml'
import sql from 'highlight.js/lib/languages/sql'
import bash from 'highlight.js/lib/languages/bash'
import json from 'highlight.js/lib/languages/json'
import css from 'highlight.js/lib/languages/css'
import yaml from 'highlight.js/lib/languages/yaml'
import markdown from 'highlight.js/lib/languages/markdown'
import python from 'highlight.js/lib/languages/python'
import cpp from 'highlight.js/lib/languages/cpp'
import go from 'highlight.js/lib/languages/go'
import properties from 'highlight.js/lib/languages/properties'
import DOMPurify from 'dompurify'
import type { LanguageFn } from 'highlight.js'
import type { TocItem } from '@/hooks/useArticleToc'

const props = defineProps<{
  /** Markdown 源文本 */
  contentMd: string
}>()

const emit = defineEmits<{
  /** 渲染完成后向上抛出目录项列表（供文章详情页联动目录导航） */
  (e: 'toc-updated', toc: TocItem[]): void
}>()

const registered: Record<string, LanguageFn> = {
  javascript,
  typescript,
  java,
  xml,
  sql,
  bash,
  json,
  css,
  yaml,
  markdown,
  python,
  cpp,
  go,
  properties
}
Object.entries(registered).forEach(([name, lang]) => hljs.registerLanguage(name, lang))

const aliasMap: Record<string, string> = {
  js: 'javascript',
  ts: 'typescript',
  html: 'xml',
  yml: 'yaml',
  py: 'python',
  sh: 'bash',
  shell: 'bash',
  ini: 'properties'
}

const headingIds = new Map<string, number>()

function slugify(text: string): string {
  const base = text
    .toLowerCase()
    .trim()
    .replace(/[^\p{L}\p{N}]+/gu, '-')
    .replace(/^-+|-+$/g, '')
  const key = base || 'section'
  const count = headingIds.get(key) ?? 0
  headingIds.set(key, count + 1)
  return count === 0 ? key : `${key}-${count + 1}`
}

const toc: TocItem[] = []
const html = ref('')

const markdownIt = new MarkdownIt({
  html: false,
  linkify: true,
  typographer: true,
  highlight(str: string, lang: string): string {
    const name = aliasMap[lang] ?? lang
    const code = hljs.getLanguage(name)
      ? hljs.highlight(str, { language: name }).value
      : markdownIt.utils.escapeHtml(str)
    const cls = lang ? ` class="language-${lang}"` : ''
    return `<pre class="hljs"><code${cls}>${code}</code></pre>`
  }
})

markdownIt.renderer.rules.heading_open = (tokens, idx): string => {
  const tag = tokens[idx]!.tag
  const inline = tokens[idx + 1]
  const text = inline?.content ?? ''
  const id = slugify(text)
  toc.push({ level: Number(tag.slice(1)), text, id })
  return `<${tag} id="${id}">`
}

// 原 image 渲染规则（markdown-it 默认实现），保留其输出再附加懒加载属性
const defaultImageRule = markdownIt.renderer.rules.image

// 图片懒加载：长文首屏不一次性请求全部图片，滚动到可视区附近才加载（frontend-ui-audit）
markdownIt.renderer.rules.image = (tokens, idx, options, env, self) => {
  const html = defaultImageRule?.(tokens, idx, options, env, self) ?? ''
  // 默认规则输出 `<img src=... alt=...>`，在此补 loading="lazy"（DOMPurify ALLOWED_ATTR 已放行）
  return html.replace('<img', '<img loading="lazy"')
}

/** 渲染 Markdown 并做 XSS 白名单过滤：先清空目录缓存，再渲染 + 净化 */
function render(md: string): string {
  toc.length = 0
  headingIds.clear()
  const raw = markdownIt.render(md)
  return DOMPurify.sanitize(raw, {
    ALLOWED_TAGS: [
      'h1', 'h2', 'h3', 'h4', 'h5', 'h6',
      'p', 'br', 'strong', 'em', 'del', 'u',
      'code', 'pre', 'span', 'blockquote',
      'ul', 'ol', 'li', 'a', 'img',
      'table', 'thead', 'tbody', 'tr', 'th', 'td',
      'hr'
    ],
    ALLOWED_ATTR: ['id', 'class', 'href', 'title', 'src', 'alt', 'target', 'rel', 'align', 'loading']
  })
}

watch(
  () => props.contentMd,
  (md) => {
    if (!md) {
      html.value = ''
      emit('toc-updated', [])
      return
    }
    html.value = render(md)
    emit('toc-updated', [...toc])
  },
  { immediate: true }
)
</script>

<template>
  <div class="md-body" v-html="html" />
</template>

<style lang="scss">
/* A-P1-04：Markdown 正文样式已迁出至全局资产 src/assets/markdown.scss（.md-body 唯一前缀隔离，非 scoped，
   属性选择器丢失风险由前缀规避），此处仅引入。配色/字号 token 化说明见该文件头部注释 */
@use '@/assets/markdown.scss';
</style>
