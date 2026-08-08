<script setup lang="ts">
/**
 * 搜索结果页（公开两栏布局内的右侧内容）：从 URL query 读取关键字并展示文章全文检索结果。
 * - 关键字来自 NavBar 搜索框回车跳转的 /search?q=（仅文章搜索）
 * - 无限滚动由 useInfiniteScroll 提供；高亮片段渲染前先 XSS 转义再替换 <em>（renderHighlight）
 */
import { computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { searchApi } from '@sca/api'
import { renderHighlight } from '@sca/utils'
import { useInfiniteScroll } from '@/hooks/useInfiniteScroll'
import type { ArticleSearchHit } from '@sca/types'

const route = useRoute()
const router = useRouter()

/** 搜索关键字（来自 URL ?q=） */
const keyword = computed(() => (route.query.q as string) ?? '')

/** 搜索结果：按关键字分页拉取（关键字清空时返回空结果） */
const { list, total, loading, hasMore, loadMore, reset } = useInfiniteScroll<ArticleSearchHit>(
  (page, size) => {
    if (!keyword.value) {
      return Promise.resolve({
        records: [],
        total: 0,
        page,
        size,
        pages: 0,
        hasPrevious: false,
        hasNext: false
      })
    }
    return searchApi.searchArticles({ keyword: keyword.value, page, size })
  }
)

/** 关键字变化：重置列表并重新加载（immediate 保证直链 /search?q= 也触发） */
watch(
  keyword,
  () => {
    reset()
    loadMore()
  },
  { immediate: true }
)

/** 跳转文章详情（搜索结果同页打开） */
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

<template>
  <div class="max-w-5xl mx-auto px-4 py-6">
    <!-- 标题与结果数 -->
    <div class="flex items-center justify-between mb-6">
      <h2 class="text-xl font-semibold text-gray-800">搜索「{{ keyword }}」</h2>
      <n-text depth="3" class="text-sm">共 {{ total }} 条结果</n-text>
    </div>

    <!-- 加载骨架 -->
    <div v-if="loading && list.length === 0" class="space-y-4">
      <div v-for="i in 4" :key="i" class="bg-white rounded-xl border border-gray-100 p-5">
        <n-skeleton text :repeat="1" width="55%" class="mb-3" />
        <n-skeleton text :repeat="2" width="90%" class="mb-4" />
        <n-skeleton text :repeat="1" width="35%" />
      </div>
    </div>

    <!-- 空结果 -->
    <div v-else-if="keyword && list.length === 0" class="py-16">
      <n-empty description="未找到相关内容，换个关键词试试" />
    </div>

    <!-- 结果列表 -->
    <div v-else class="space-y-4">
      <div
        v-for="item in list"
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

      <!-- 触底加载状态 -->
      <div v-if="list.length" class="py-6 text-center text-sm text-gray-400">
        <template v-if="loading">加载中...</template>
        <template v-else-if="!hasMore">— 没有更多内容了 —</template>
      </div>
    </div>
  </div>
</template>

<style scoped>
/* 搜索高亮样式（renderHighlight 渲染的 <mark>），浅黄底 + 深棕字区分命中词 */
:deep(.search-highlight) {
  background: #fde68a;
  color: #92400e;
  border-radius: 2px;
  padding: 0 1px;
}
</style>