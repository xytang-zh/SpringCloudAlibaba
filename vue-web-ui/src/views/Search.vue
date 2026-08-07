<template>
  <div class="max-w-5xl mx-auto px-4 py-6">
    <!-- 标题与结果数 -->
    <div class="flex items-center justify-between mb-6">
      <h2 class="text-xl font-semibold text-gray-800">搜索「{{ keyword }}」</h2>
      <n-text depth="3" class="text-sm">共 {{ result.total }} 条结果</n-text>
    </div>

    <!-- 加载骨架 -->
    <div v-if="loading" class="space-y-4">
      <div v-for="i in 4" :key="i" class="bg-white rounded-xl border border-gray-100 p-5">
        <n-skeleton text :repeat="1" width="55%" class="mb-3" />
        <n-skeleton text :repeat="2" width="90%" class="mb-4" />
        <n-skeleton text :repeat="1" width="35%" />
      </div>
    </div>

    <!-- 空结果 -->
    <div v-else-if="keyword && result.records.length === 0" class="py-16">
      <n-empty description="未找到相关内容，换个关键词试试" />
    </div>

    <!-- 结果列表 -->
    <div v-else class="space-y-4">
      <div
        v-for="item in result.records"
        :key="item.id"
        class="bg-white rounded-xl border border-gray-100 shadow-sm hover:shadow-md transition-all cursor-pointer p-5"
        @click="goDetail(item.id)"
      >
        <h3 class="text-lg font-semibold text-gray-800 mb-2" v-html="highlightHtml(item.title)" />
        <div
          v-if="item.summary"
          class="text-sm text-gray-500 line-clamp-2 block mb-3"
          v-html="highlightHtml(item.summary)"
        />
        <div class="flex items-center gap-4 text-xs text-gray-400">
          <span>{{ item.views }} 阅读</span>
          <span>{{ item.likes }} 点赞</span>
          <span v-if="item.publishTime">{{ formatTime(item.publishTime) }}</span>
        </div>
      </div>

      <!-- 分页 -->
      <div v-if="result.total > size" class="flex justify-center pt-4">
        <n-pagination
          :page="page"
          :page-size="size"
          :item-count="result.total"
          @update:page="onPageChange"
        />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
/**
 * 搜索结果页：从 URL query 读取关键字并展示文章全文检索结果（高亮 + 分页）。
 * - 关键字来自 NavBar 搜索框回车跳转的 /search?q=（仅文章搜索）
 * - 高亮片段渲染前先 XSS 转义再替换 <em>（renderHighlight），禁止直接 v-html 未转义原文
 */
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { searchApi } from '@sca/api'
import { renderHighlight } from '@sca/utils'
import type { ArticleSearchHit, PageResult } from '@sca/types'

const route = useRoute()
const router = useRouter()

/** 搜索关键字（来自 URL ?q=） */
const keyword = computed(() => (route.query.q as string) ?? '')

/** 搜索结果分页数据 */
const result = ref<PageResult<ArticleSearchHit>>({
  records: [],
  total: 0,
  page: 1,
  size: 10,
  pages: 0,
  hasPrevious: false,
  hasNext: false
})
/** 加载中标识 */
const loading = ref(false)
/** 当前页码 */
const page = ref(1)
/** 每页条数 */
const size = 10

/** 执行搜索：关键字为空直接清空结果，不请求后端 */
async function doSearch(p: number) {
  if (!keyword.value) {
    result.value = { ...result.value, records: [], total: 0, page: 1, pages: 0 }
    return
  }
  loading.value = true
  try {
    result.value = await searchApi.searchArticles({ keyword: keyword.value, page: p, size })
  } finally {
    loading.value = false
  }
}

/** 关键字变化：重置到第一页并搜索（immediate 保证直链 /search?q= 也触发） */
watch(
  keyword,
  () => {
    page.value = 1
    doSearch(1)
  },
  { immediate: true }
)

/** 翻页：更新页码并重新搜索 */
function onPageChange(p: number) {
  page.value = p
  doSearch(p)
}

/** 跳转文章详情 */
function goDetail(id: string) {
  router.push(`/articles/${id}`)
}

/** 渲染高亮片段（XSS 安全：先转义原文再替换 <em> 为高亮 <mark>） */
function highlightHtml(text?: string): string {
  return renderHighlight(text ?? '')
}

/** 时间格式化：ISO 时间裁剪为 "YYYY-MM-DD" */
function formatTime(value?: string): string {
  if (!value) {
    return ''
  }
  return value.replace('T', ' ').slice(0, 10)
}
</script>

<style scoped>
/* 搜索高亮样式（renderHighlight 渲染的 <mark>），浅黄底 + 深棕字区分命中词 */
:deep(.search-highlight) {
  background: #fde68a;
  color: #92400e;
  border-radius: 2px;
  padding: 0 1px;
}
</style>