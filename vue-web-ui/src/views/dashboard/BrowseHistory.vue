<script setup lang="ts">
/**
 * 浏览历史页（个人主页·内容管理）：最近 90 天浏览过的文章，时间倒序。
 * @description 分页加载 + 点击跳转文章详情；同日重复浏览已在后端去重合并。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { browseHistoryApi } from '@sca/api'
import type { BrowseHistoryVO } from '@sca/types'
import type { PageResult } from '@sca/types'

const router = useRouter()

/** 浏览历史列表 */
const records = ref<BrowseHistoryVO[]>([])
/** 分页信息 */
const pageInfo = ref<Pick<PageResult<BrowseHistoryVO>, 'total' | 'hasNext'>>({ total: 0, hasNext: false })
/** 当前页码 */
const page = ref(1)
/** 加载中标识 */
const loading = ref(false)

/** 加载一页（追加） */
async function loadPage() {
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    const result = await browseHistoryApi.pageBrowseHistory(page.value)
    records.value = page.value === 1 ? result.records : [...records.value, ...result.records]
    pageInfo.value = result
  } finally {
    loading.value = false
  }
}

/** 加载下一页 */
function loadMore() {
  page.value += 1
  loadPage()
}

/** 格式化时间（YYYY-MM-DD HH:mm） */
function formatTime(value?: string) {
  if (!value) {
    return ''
  }
  const date = new Date(value)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

onMounted(loadPage)
</script>

<template>
  <div class="max-w-4xl mx-auto">
    <div class="flex items-center justify-between mb-4">
      <h2 class="text-xl font-semibold text-gray-800">浏览历史</h2>
      <span class="text-xs text-gray-400">最近 90 天，{{ pageInfo.total }} 条</span>
    </div>

    <n-empty v-if="!loading && records.length === 0" description="暂无浏览记录" class="py-16" />

    <div v-else class="bg-white rounded-2xl border border-gray-100 divide-y divide-gray-50">
      <div
        v-for="item in records"
        :key="`${item.articleId}-${item.browseDate}`"
        class="px-4 py-3 hover:bg-gray-50 transition-colors cursor-pointer"
        @click="router.push(`/articles/${item.articleId}`)"
      >
        <div class="text-sm text-gray-800 font-medium truncate">{{ item.articleTitle }}</div>
        <div class="text-xs text-gray-400 mt-1">
          <span>浏览于 {{ formatTime(item.browseTime) }}</span>
        </div>
      </div>

      <div class="text-center py-3">
        <n-button v-if="pageInfo.hasNext" size="small" secondary :loading="loading" @click="loadMore">
          加载更多
        </n-button>
        <span v-else-if="records.length > 0" class="text-xs text-gray-400">没有更多了</span>
      </div>
    </div>
  </div>
</template>