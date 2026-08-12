<script setup lang="ts">
/**
 * 搜索结果页（公开两栏布局内的右侧内容）：从 URL query 读取关键字，按「文章/评论」切换展示全文检索结果。
 * - 关键字来自 NavBar 搜索框回车跳转的 /search?q=（文章 + 评论）
 * - 无限滚动由 useInfiniteScroll 提供；高亮片段渲染前先 XSS 转义再替换 <em>（renderHighlight）
 * - 评论命中展示内容高亮 + 所属文章标题，点击跳转文章详情
 */
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { searchApi } from '@sca/api'
import { renderHighlight } from '@sca/utils'
import { useInfiniteScroll } from '@/hooks/useInfiniteScroll'
import type { ArticleSearchHit, CommentSearchHit } from '@sca/types'

const route = useRoute()
const router = useRouter()

/** 搜索关键字（来自 URL ?q=） */
const keyword = computed(() => (route.query.q as string) ?? '')

/** 搜索类型：article=文章 comment=评论 */
const activeType = ref<'article' | 'comment'>('article')

/** 空分页结果（关键字为空时返回，避免无效请求） */
const emptyPage = (page: number, size: number): any => ({
  records: [],
  total: 0,
  page,
  size,
  pages: 0,
  hasPrevious: false,
  hasNext: false
})

/** 文章搜索结果（无限滚动） */
const articleScroll = useInfiniteScroll<ArticleSearchHit>((page, size) => {
  if (!keyword.value) {
    return Promise.resolve(emptyPage(page, size))
  }
  return searchApi.searchArticles({ keyword: keyword.value, page, size })
})

/** 评论搜索结果（无限滚动，复用同一关键字） */
const commentScroll = useInfiniteScroll<CommentSearchHit>((page, size) => {
  if (!keyword.value) {
    return Promise.resolve(emptyPage(page, size))
  }
  return searchApi.searchComments({ keyword: keyword.value, page, size })
})

// 解构出顶层 ref 供模板直接使用（useInfiniteScroll 返回普通对象，模板中不自动解包其 ref 属性）
const {
  list: articleList,
  total: articleTotal,
  loading: articleLoading,
  hasMore: articleHasMore
} = articleScroll
const {
  list: commentList,
  total: commentTotal,
  loading: commentLoading,
  hasMore: commentHasMore
} = commentScroll

/** 关键字变化：重置两种列表并重新加载（immediate 保证直链 /search?q= 也触发） */
watch(
  keyword,
  () => {
    articleScroll.reset()
    articleScroll.loadMore()
    commentScroll.reset()
    commentScroll.loadMore()
  },
  { immediate: true }
)

/** 跳转文章详情（文章命中 / 评论命中均进入所属文章） */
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
  <div class="w-full px-4 py-6">
    <!-- 标题与结果数 -->
    <div class="flex items-center justify-between mb-6">
      <h2 class="page-title">搜索「{{ keyword }}」</h2>
      <n-text depth="3" class="text-body">
        共 {{ activeType === 'article' ? articleTotal : commentTotal }} 条结果
      </n-text>
    </div>

    <!-- 类型切换 -->
    <n-tabs v-model:value="activeType" type="line" class="mb-4">
      <n-tab-pane name="article" tab="文章" />
      <n-tab-pane name="comment" tab="评论" />
    </n-tabs>

    <!-- ============ 文章搜索结果 ============ -->
    <template v-if="activeType === 'article'">
      <!-- 空关键字引导：优先于未找到/列表分支，避免渲染空白 -->
      <div v-if="!keyword.trim()" class="blank-page">
        <n-empty description="请输入关键字开始搜索" />
      </div>

      <!-- 加载骨架 -->
      <div v-else-if="articleLoading && articleList.length === 0" class="space-y-4">
        <n-card v-for="i in 4" :key="i" :bordered="true">
          <n-skeleton text :repeat="1" width="55%" class="mb-3" />
          <n-skeleton text :repeat="2" width="90%" class="mb-4" />
          <n-skeleton text :repeat="1" width="35%" />
        </n-card>
      </div>

      <!-- 空结果 -->
      <div v-else-if="keyword && articleList.length === 0" class="blank-page">
        <n-empty description="未找到相关文章，换个关键词试试" />
      </div>

      <!-- 结果列表 -->
      <div v-else class="space-y-4">
        <n-card
          v-for="item in articleList"
          :key="item.id"
          class="card-hover cursor-pointer"
          :bordered="true"
          @click="goDetail(item.id)"
        >
          <h3 class="text-body-lg font-semibold text-gray-800 mb-2" v-html="highlightHtml(item.title)" />
          <div
            v-if="item.contentSnippet"
            class="text-body text-gray-500 line-clamp-2 block mb-3"
            v-html="highlightHtml(item.contentSnippet)"
          />
          <div class="flex items-center gap-4 text-xs text-gray-400">
            <span>{{ item.views }} 阅读</span>
            <span>{{ item.likes }} 点赞</span>
            <span v-if="item.publishTime">{{ formatTime(item.publishTime) }}</span>
          </div>
        </n-card>

        <!-- 触底加载状态 -->
        <div v-if="articleList.length" class="py-6 text-center text-body text-gray-400">
          <template v-if="articleLoading">加载中...</template>
          <template v-else-if="!articleHasMore">— 没有更多内容了 —</template>
        </div>
      </div>
    </template>

    <!-- ============ 评论搜索结果 ============ -->
    <template v-else>
      <!-- 空关键字引导：优先于未找到/列表分支，避免渲染空白 -->
      <div v-if="!keyword.trim()" class="blank-page">
        <n-empty description="请输入关键字开始搜索" />
      </div>

      <!-- 加载骨架 -->
      <div v-else-if="commentLoading && commentList.length === 0" class="space-y-4">
        <n-card v-for="i in 4" :key="i" :bordered="true">
          <n-skeleton text :repeat="2" width="90%" class="mb-3" />
          <n-skeleton text :repeat="1" width="40%" />
        </n-card>
      </div>

      <!-- 空结果 -->
      <div v-else-if="keyword && commentList.length === 0" class="blank-page">
        <n-empty description="未找到相关评论，换个关键词试试" />
      </div>

      <!-- 评论列表 -->
      <div v-else class="space-y-4">
        <n-card
          v-for="item in commentList"
          :key="item.id"
          class="card-hover cursor-pointer"
          :bordered="true"
          @click="goDetail(item.articleId)"
        >
          <div class="text-body text-gray-700 mb-2" v-html="highlightHtml(item.content)" />
          <div class="flex items-center gap-3 text-xs text-gray-400">
            <span class="font-medium text-gray-500">{{ item.nickname }}</span>
            <span>来自：{{ item.articleTitle }}</span>
            <span v-if="item.createTime">{{ formatTime(item.createTime) }}</span>
          </div>
        </n-card>

        <!-- 触底加载状态 -->
        <div v-if="commentList.length" class="py-6 text-center text-body text-gray-400">
          <template v-if="commentLoading">加载中...</template>
          <template v-else-if="!commentHasMore">— 没有更多内容了 —</template>
        </div>
      </div>
    </template>
  </div>
</template>