<script setup lang="ts">
/**
 * 浏览历史页（个人主页·内容管理）：最近 90 天浏览过的文章，时间倒序。
 * @description 复用首页 ArticleCard（视觉与交互一致），并额外展示最近浏览时间；同日重复浏览已在后端去重合并。
 */
import { onMounted, ref } from 'vue'
import { browseHistoryApi } from '@sca/api'
import ArticleCard from '@/components/ArticleCard.vue'
import type { ArticleVO, BrowseHistoryVO } from '@sca/types'
import type { PageResult } from '@sca/types'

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

/** BrowseHistoryVO → ArticleVO 映射：供 ArticleCard 消费（ID/标题/统计对齐文章模型） */
function toArticle(record: BrowseHistoryVO): ArticleVO {
  return {
    id: record.articleId,
    title: record.articleTitle,
    excerpt: record.excerpt,
    authorId: record.authorId,
    views: record.views,
    likes: record.likes,
    favorites: record.favorites,
    comments: record.comments,
    publishTime: record.publishTime
  }
}

onMounted(loadPage)
</script>

<template>
  <div class="w-full">
    <div class="flex items-center justify-end mb-4">
      <span class="text-xs text-gray-400">最近 90 天，{{ pageInfo.total }} 条</span>
    </div>

    <n-spin :show="loading">
      <div v-if="records.length" class="space-y-4">
        <ArticleCard
          v-for="item in records"
          :key="`${item.articleId}-${item.browseTime}`"
          :article="toArticle(item)"
          :browse-time="item.browseTime"
        />
      </div>
      <n-empty v-else-if="!loading" description="暂无浏览记录" class="blank-page" />
    </n-spin>

    <div v-if="records.length" class="text-center py-4">
      <n-button v-if="pageInfo.hasNext" size="small" secondary :loading="loading" @click="loadMore">
        加载更多
      </n-button>
      <span v-else class="text-xs text-gray-400">没有更多了</span>
    </div>
  </div>
</template>