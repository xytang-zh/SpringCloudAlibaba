<script setup lang="ts">
/**
 * 浏览历史页（个人主页·内容管理）：最近 90 天浏览过的文章，时间倒序。
 * @description 复用首页 ArticleCard（视觉与交互一致），并额外展示最近浏览时间；同日重复浏览已在后端去重合并。
 * 加载交互与首页/搜索一致：无限滚动（useInfiniteScroll，触底自动加载）。
 */
import { browseHistoryApi } from '@sca/api'
import { useInfiniteScroll } from '@/hooks/useInfiniteScroll'
import ArticleCard from '@/components/ArticleCard.vue'
import type { ArticleVO, BrowseHistoryVO } from '@sca/types'

/** 浏览历史列表（无限滚动，默认每页 20 条对齐接口默认值） */
const { list: records, total, loading, hasMore } = useInfiniteScroll<BrowseHistoryVO>(
  (page, size) => browseHistoryApi.pageBrowseHistory(page, size)
)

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
</script>

<template>
  <div class="w-full">
    <div class="flex items-center justify-end mb-4">
      <span class="text-xs text-text3">最近 90 天，{{ total }} 条</span>
    </div>

    <n-spin :show="loading && records.length === 0">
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

    <!-- 触底加载状态（与首页/搜索页同款文案档位） -->
    <div v-if="records.length" class="py-6 text-center text-body text-text3">
      <template v-if="loading">加载中...</template>
      <template v-else-if="!hasMore">— 没有更多内容了 —</template>
    </div>
  </div>
</template>