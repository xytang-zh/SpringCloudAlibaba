<script setup lang="ts">
/**
 * 博客首页（CSDN 风格）：卡片流 + 无限滚动 + 排序切换。
 * - 文章卡片复用 ArticleCard（分区点击：作者→作者主页、标题/内容→新标签页详情、点赞/收藏→直接操作）
 * - 无限滚动由 useInfiniteScroll 提供：滚动到底部自动加载下一批（每批 10 条）
 */
import { ref } from 'vue'
import { articleApi } from '@sca/api'
import { useInfiniteScroll } from '@/hooks/useInfiniteScroll'
import ArticleCard from '@/components/ArticleCard.vue'
import type { ArticleVO } from '@sca/types'

/** 排序方式：time=最新 hot=最热 */
const sort = ref<'time' | 'hot'>('time')

/** 无限滚动：按当前排序分页拉取文章列表 */
const { list, loading, hasMore, loadMore, reset } = useInfiniteScroll<ArticleVO>(
  (page, size) => articleApi.pageArticles({ page, size, sort: sort.value })
)

/** 切换排序：重置列表后重新加载第一页，并回顶到新列表起点（避免停留在旧列表的滚动位置产生「没切换」错觉） */
function changeSort(s: 'time' | 'hot') {
  if (sort.value === s) {
    return
  }
  sort.value = s
  reset()
  loadMore()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}
</script>

<template>
  <div class="w-full px-4 py-6">
    <!-- 工具条：排序切换（最新/最热），置于左侧，无标题文本 -->
    <div class="flex items-center mb-6">
      <n-radio-group :value="sort" @update:value="changeSort">
        <n-radio-button value="time">最新</n-radio-button>
        <n-radio-button value="hot">最热</n-radio-button>
      </n-radio-group>
    </div>

    <!-- 文章卡片流 -->
    <div v-if="list.length" class="space-y-4">
      <ArticleCard v-for="article in list" :key="article.id" :article="article" />
    </div>

    <!-- 空态 -->
    <n-empty v-else-if="!loading" description="暂无内容，敬请期待" class="blank-page" />

    <!-- 触底加载状态：加载中显示「加载中...」，无更多显示「没有更多了」 -->
    <div v-if="list.length" class="py-6 text-center text-body text-text3">
      <template v-if="loading">加载中...</template>
      <template v-else-if="!hasMore">— 没有更多内容了 —</template>
    </div>
  </div>
</template>