<script setup lang="ts">
/**
 * 收藏页（公开菜单）：展示我收藏的文章卡片流（无限滚动）。
 * - 未登录：空态 + 登录引导
 */
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { articleApi } from '@sca/api'
import { useUserStore } from '@/store/user'
import { useInfiniteScroll } from '@/hooks/useInfiniteScroll'
import ArticleCard from '@/components/ArticleCard.vue'
import type { ArticleVO, PageResult } from '@sca/types'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

/** 是否已登录 */
const isLoggedIn = computed(() => userStore.token !== '')

/** 未登录时的空分页 */
const EMPTY_PAGE: PageResult<ArticleVO> = {
  records: [],
  total: 0,
  page: 1,
  size: 10,
  pages: 0,
  hasPrevious: false,
  hasNext: false
}

/** 我收藏的文章卡片流：未登录返回空页 */
const { list, loading, hasMore } = useInfiniteScroll<ArticleVO>(
  (page, size) => {
    if (!isLoggedIn.value) {
      return Promise.resolve(EMPTY_PAGE)
    }
    return articleApi.myFavorites(page, size)
  }
)

/** 跳转登录页（携带 redirect 回跳） */
function goLogin() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}
</script>

<template>
  <div class="max-w-5xl mx-auto px-4 py-6">
    <h2 class="text-xl font-semibold text-gray-800 mb-6">收藏</h2>

    <!-- 未登录：空态 + 登录引导 -->
    <div v-if="!isLoggedIn" class="py-16 text-center">
      <n-empty description="登录后查看你收藏的文章" class="mb-4">
        <template #extra>
          <n-button type="primary" @click="goLogin">立即登录</n-button>
        </template>
      </n-empty>
    </div>

    <!-- 收藏文章卡片流 -->
    <template v-else>
      <div v-if="list.length" class="space-y-4">
        <ArticleCard v-for="article in list" :key="article.id" :article="article" />
      </div>
      <n-empty v-else-if="!loading" description="还没有收藏文章" class="py-16" />
      <div v-if="list.length" class="py-6 text-center text-sm text-gray-400">
        <template v-if="loading">加载中...</template>
        <template v-else-if="!hasMore">— 没有更多内容了 —</template>
      </div>
    </template>
  </div>
</template>