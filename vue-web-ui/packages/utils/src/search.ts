/**
 * @sca/utils 搜索高亮模块：高亮片段的安全渲染辅助。
 * @description ES 搜索接口返回的高亮片段含 `<em>` 标记，命中原文可能含 `<script>` 等 HTML。
 * 渲染前必须先 HTML 转义原文再用高亮标签替换 `<em>`，禁止直接 `v-html` 未转义内容。
 */

/** HTML 特殊字符转义映射（& 必须最先替换，避免二次转义） */
const HTML_ESCAPE_MAP: Record<string, string> = {
  '&': '&amp;',
  '<': '&lt;',
  '>': '&gt;',
  '"': '&quot;',
  "'": '&#39;'
}

/**
 * 对字符串做 HTML 实体转义，返回可安全插入 DOM 的纯文本。
 * @param value 原始字符串（可能含 `<script>` 等 HTML 片段）
 * @returns 转义后的字符串（`<` → `&lt;` 等）
 */
export function escapeHtml(value: string): string {
  return value.replace(/[&<>"']/g, (ch) => HTML_ESCAPE_MAP[ch] ?? ch)
}

/**
 * 将 ES 高亮片段渲染为可安全用于 `v-html` 的 HTML。
 *
 * 流程：先整体转义原文（使 `<script>` 失效），再把转义后的 `&lt;em&gt;` / `&lt;/em&gt;`
 * 替换为高亮标签 `<mark class="search-highlight">`，最终只有高亮标签是真实 HTML。
 *
 * @param highlighted 含 `<em>` 的高亮片段（搜索接口返回）
 * @returns 安全 HTML，可配合全局样式 `.search-highlight` 展示高亮
 */
export function renderHighlight(highlighted: string): string {
  const escaped = escapeHtml(highlighted)
  return escaped
    .replace(/&lt;em&gt;/g, '<mark class="search-highlight">')
    .replace(/&lt;\/em&gt;/g, '</mark>')
}